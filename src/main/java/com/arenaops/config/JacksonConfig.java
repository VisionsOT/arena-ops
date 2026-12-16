package com.arenaops.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 统一时间格式：LocalDateTime <-> "yyyy-MM-dd HH:mm:ss"。
 * 说明：spring.jackson.date-format 只作用于 java.util.Date，
 * LocalDateTime 必须显式注册序列化器，否则前端会拿到 ISO 格式（带 T 和纳秒）。
 */
@Configuration
public class JacksonConfig {

    public static final String DATETIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    public static final String DATE_PATTERN = "yyyy-MM-dd";

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern(DATETIME_PATTERN);
        DateTimeFormatter df = DateTimeFormatter.ofPattern(DATE_PATTERN);
        return builder -> {
            builder.serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(dtf));
            builder.deserializerByType(LocalDateTime.class, new LocalDateTimeDeserializer(dtf));
            builder.serializerByType(LocalDate.class, new LocalDateSerializer(df));
            builder.deserializerByType(LocalDate.class, new LocalDateDeserializer(df));
            builder.modules(new JavaTimeModule());
        };
    }

    /**
     * 供非 Web 场景（如实验指标落库前的 JSON 快照）复用的 ObjectMapper。
     */
    @Bean
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        JavaTimeModule module = new JavaTimeModule();
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern(DATETIME_PATTERN);
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(dtf));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(dtf));
        mapper.registerModule(module);
        mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper;
    }
}
