package edu.sst.volunteershifthub.config;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.DateTimeException;
import java.time.temporal.ChronoUnit;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.type.LogicalType;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class JsonConfiguration {
    @Bean
    Jackson2ObjectMapperBuilderCustomizer strictTextInput() {
        return builder -> builder.postConfigurer(mapper -> mapper.coercionConfigFor(LogicalType.Textual)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }

    @Bean
    SimpleModule offsetTimestamps() {
        SimpleModule module = new SimpleModule();
        module.addDeserializer(Instant.class, new JsonDeserializer<Instant>() {
            @Override
            public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                if (parser.hasToken(JsonToken.VALUE_STRING)) {
                    try {
                        OffsetDateTime date = OffsetDateTime.parse(parser.getText());
                        if (date.getYear() >= 1 && date.getYear() <= 9999) {
                            return date.toInstant().truncatedTo(ChronoUnit.MICROS);
                        }
                    } catch (DateTimeException ignored) {
                        // Use the same validation response for all invalid timestamps.
                    }
                }
                return context.reportInputMismatch(Instant.class, "Use ISO-8601 date/time with an explicit offset.");
            }
        });
        return module;
    }
}
