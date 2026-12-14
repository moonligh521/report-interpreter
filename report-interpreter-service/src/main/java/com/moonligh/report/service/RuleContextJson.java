package com.moonligh.report.service;

import java.io.IOException;
import java.time.Instant;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.moonligh.report.domain.rule.RuleContext;

/**
 * RuleContext 快照按 record 做 JSON 编解码，时间用 ISO-8601 字符串，不经过 Map。
 */
public final class RuleContextJson {

    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(instantModule());

    private RuleContextJson() {
    }

    /** 把规则上下文写成 JSON。 */
    public static String write(RuleContext context) {
        // 序列化
        try {
            return MAPPER.writeValueAsString(context);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException("RuleContext 序列化失败", e);
        }
    }

    /** 把 JSON 读回规则上下文。 */
    public static RuleContext read(String json) {
        // 反序列化
        try {
            return MAPPER.readValue(json, RuleContext.class);
        } catch (JsonProcessingException e) {
            // 反序列化失败
            throw new IllegalStateException("RuleContext 反序列化失败", e);
        }
    }

    /** 注册时间的 ISO-8601 读写。 */
    private static SimpleModule instantModule() {
        // 建一个时间模块
        SimpleModule module = new SimpleModule("report-instant");
        // 写出时变成字符串
        module.addSerializer(Instant.class, new StdSerializer<>(Instant.class) {
            /** 把时间写成 ISO-8601。 */
            @Override
            public void serialize(Instant value, JsonGenerator gen, SerializerProvider provider) throws IOException {
                // 写成字符串
                gen.writeString(value.toString());
            }
        });
        // 读入时按字符串解析
        module.addDeserializer(Instant.class, new StdDeserializer<>(Instant.class) {
            /** 把 ISO-8601 解析成时间。 */
            @Override
            public Instant deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
                // 按 ISO-8601 解析
                return Instant.parse(p.getValueAsString());
            }
        });
        // 返回时间模块
        return module;
    }
}
