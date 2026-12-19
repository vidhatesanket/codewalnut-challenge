package com.codewalnut.searchhub.catalog;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

public class StrictBooleanDeserializer extends StdDeserializer<Boolean> {
    public StrictBooleanDeserializer() {
        super(Boolean.class);
    }

    @Override
    public Boolean deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonToken token = parser.currentToken();
        if (token == JsonToken.VALUE_TRUE)
            return true;
        if (token == JsonToken.VALUE_FALSE)
            return false;
        throw JsonMappingException.from(parser, "active must be a JSON boolean");
    }
}
