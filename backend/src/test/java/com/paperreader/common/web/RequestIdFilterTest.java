package com.paperreader.common.web;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.*;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;
import java.io.IOException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RequestIdFilterTest {
    Logger logger;
    ListAppender<ILoggingEvent> appender;
    @BeforeEach void capture() {
        logger=(Logger)LoggerFactory.getLogger(RequestIdFilter.class);
        appender=new ListAppender<>();appender.start();logger.addAppender(appender);
    }
    @AfterEach void release() {logger.detachAppender(appender);appender.stop();}
    @Test void logsStatusRouteDurationAndSameRequestIdWithoutSecrets() throws Exception {
        var request=new MockHttpServletRequest("POST","/api/v1/auth/login");
        request.setQueryString("password=query-secret");request.addHeader("Authorization","Bearer token-secret");
        request.setContent("body-secret".getBytes());request.addHeader("X-Request-Id","untrusted-id");
        var response=new MockHttpServletResponse();
        new RequestIdFilter().doFilter(request,response,(req,res)->{
            req.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,"/api/v1/auth/login");
            ((jakarta.servlet.http.HttpServletResponse)res).setStatus(401);
        });
        String id=(String)request.getAttribute(RequestIdFilter.ATTRIBUTE);
        assertDoesNotThrow(()->UUID.fromString(id));assertEquals(id,response.getHeader("X-Request-Id"));
        assertEquals(1,appender.list.size());String line=appender.list.get(0).getFormattedMessage();
        assertTrue(line.contains("requestId="+id));assertTrue(line.contains("method=POST"));
        assertTrue(line.contains("route=/api/v1/auth/login"));assertTrue(line.contains("status=401"));
        assertTrue(line.matches(".*elapsedMs=\\d+.*"));
        for(String secret:new String[]{"query-secret","token-secret","body-secret","untrusted-id"})assertFalse(line.contains(secret));
    }
    @Test void exceptionIsRethrownAndLoggedAsFailure() {
        var failure=new IOException("private details");
        var request=new MockHttpServletRequest("GET","/private-path-content");
        assertSame(failure,assertThrows(IOException.class,()->new RequestIdFilter().doFilter(request,new MockHttpServletResponse(),(req,res)->{throw failure;})));
        String line=appender.list.get(0).getFormattedMessage();
        assertTrue(line.contains("status=500"));assertTrue(line.contains("errorType=IOException"));
        assertTrue(line.contains("route=unmatched"));assertFalse(line.contains("private details"));assertFalse(line.contains("private-path-content"));
    }
}
