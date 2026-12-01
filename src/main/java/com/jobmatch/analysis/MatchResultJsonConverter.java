package com.jobmatch.analysis;

import com.jobmatch.llm.MatchResult;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.databind.json.JsonMapper;

/** Stores the validated {@link MatchResult} as JSON text. */
@Converter
public class MatchResultJsonConverter implements AttributeConverter<MatchResult, String> {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Override
    public String convertToDatabaseColumn(MatchResult value) {
        return value == null ? null : JSON.writeValueAsString(value);
    }

    @Override
    public MatchResult convertToEntityAttribute(String json) {
        return json == null ? null : JSON.readValue(json, MatchResult.class);
    }
}
