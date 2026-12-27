package com.paperreader.ai.citation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paperreader.ai.AiData.*;
import com.paperreader.common.exception.BusinessException;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

public final class CitationValidator {
    private final ObjectMapper json;
    public CitationValidator(ObjectMapper json){this.json=json;}
    public Answer validate(String raw,List<Chunk> context) {
        try {
            Answer answer=json.readValue(raw,Answer.class);
            if(answer.answer()==null || answer.answer().isBlank() || answer.answer().length()>30000
                    || !Set.of("SUPPORTED","PARTIAL","INSUFFICIENT").contains(answer.evidenceStatus()) || answer.evidenceRefs()==null)throw new IllegalArgumentException();
            Set<String> allowed=new HashSet<>(context.stream().map(c->Long.toString(c.id())).toList());
            Set<Integer> numbers=new HashSet<>();
            for(Reference reference:answer.evidenceRefs()) {
                if(!allowed.contains(reference.chunkId()) || !numbers.add(reference.citationNo()))throw new IllegalArgumentException();
            }
            for(int n=1;n<=numbers.size();n++)if(!numbers.contains(n))throw new IllegalArgumentException();
            Set<Integer> used=new HashSet<>();
            var matcher=Pattern.compile("\\[(\\d+)\\]").matcher(answer.answer());
            while(matcher.find())used.add(Integer.parseInt(matcher.group(1)));
            if(!used.equals(numbers) || (!"INSUFFICIENT".equals(answer.evidenceStatus()) && numbers.isEmpty()))throw new IllegalArgumentException();
            return answer;
        } catch(Exception ex){throw new BusinessException(HttpStatus.BAD_GATEWAY,50201,"模型输出或引用无法核验，请重试");}
    }
}
