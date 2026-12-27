package com.paperreader.learning.dto.response;
import com.paperreader.learning.entity.Preference;
import java.util.List;
public record PreferenceResponse(String paperId, boolean favorite, List<String> tags) {
    public static PreferenceResponse from(Preference p, List<String> tags) {
        return new PreferenceResponse(p.paperId.toString(), p.favorite, tags);
    }
    public static PreferenceResponse empty(String paperId) {
        return new PreferenceResponse(paperId, false, List.of());
    }
}
