package com.paperreader;

import com.paperreader.common.exception.GlobalExceptionHandler;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

/** 隔离验证 MVC 异常到公共响应的映射；鉴权由其他 API 测试覆盖。 */
class CommonExceptionApiTest {
    MockMvc mvc;
    @BeforeEach void setup() {
        mvc=MockMvcBuilders.standaloneSetup(new ErrorEndpoints())
                .setControllerAdvice(new GlobalExceptionHandler()).addFilters(new RequestIdFilter()).build();
    }
    @RestController
    static class ErrorEndpoints {
        record Body(@NotBlank String name) {}
        @PostMapping("/test/body") void body(@Valid @RequestBody Body body) {}
        @GetMapping("/test/number") void number(@RequestParam int page) {}
        // MockMvc 不执行真实容器的 multipart 解析，故在测试端点模拟解析器抛出的异常。
        @PostMapping("/test/multipart") void multipart() {throw new MultipartException("internal parser details");}
        @PostMapping("/test/oversized") void oversized() {throw new MaxUploadSizeExceededException(20);}
        @GetMapping("/test/failure") void failure() {throw new IllegalStateException("internal secret");}
    }
    @Test void wrongMethodReturns405WithAllowHeader() throws Exception {
        mvc.perform(put("/test/body")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow",containsString("POST")))
                .andExpect(jsonPath("$.code").value(40001)).andExpect(jsonPath("$.requestId").isNotEmpty());
    }
    @Test void malformedJsonAndInvalidBodyReturn400() throws Exception {
        for(String body:new String[]{"{","{\"name\":\" \"}"})
            mvc.perform(post("/test/body").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40001));
    }
    @Test void missingAndWrongTypeParametersReturn400() throws Exception {
        mvc.perform(get("/test/number")).andExpect(status().isBadRequest());
        mvc.perform(get("/test/number?page=abc")).andExpect(status().isBadRequest());
    }
    @Test void multipartParsingFailureIsSanitized() throws Exception {
        mvc.perform(post("/test/multipart")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001)).andExpect(jsonPath("$.message").value("文件上传请求不合法"))
                .andExpect(header().exists("X-Request-Id")).andExpect(content().string(not(containsString("internal parser"))));
    }
    @Test void sizeLimitKeepsSpecific413Handler() throws Exception {
        mvc.perform(post("/test/oversized")).andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value(41301));
    }
    @Test void unexpectedFailureDoesNotLeakDetails() throws Exception {
        mvc.perform(get("/test/failure")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(50001)).andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(content().string(not(containsString("internal secret"))));
    }
}
