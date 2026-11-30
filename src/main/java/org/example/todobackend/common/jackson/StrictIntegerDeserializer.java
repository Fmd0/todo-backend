package org.example.todobackend.common.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

import java.io.IOException;
import java.math.BigInteger;

/**
 * 严格整数反序列化器。
 *
 * <p>只接受 JSON 整数字面量和 null；字符串、布尔、小数都会被拒绝，避免 Jackson 默认的类型
 * 强制转换把 "30" 或 30.5 静默变成 30。范围校验留给 Service，以便返回字段级中文错误。</p>
 */
public class StrictIntegerDeserializer extends JsonDeserializer<Integer> {

    private static final BigInteger MIN = BigInteger.valueOf(Integer.MIN_VALUE);

    private static final BigInteger MAX = BigInteger.valueOf(Integer.MAX_VALUE);

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonToken token = parser.currentToken();
        if (token == JsonToken.VALUE_NULL) {
            return null;
        }
        if (token != JsonToken.VALUE_NUMBER_INT) {
            throw MismatchedInputException.from(parser, Integer.class, "expected an integer value");
        }
        BigInteger value = parser.getBigIntegerValue();
        if (value.compareTo(MIN) < 0 || value.compareTo(MAX) > 0) {
            throw MismatchedInputException.from(parser, Integer.class, "integer out of range");
        }
        return value.intValue();
    }
}
