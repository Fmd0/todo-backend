package org.example.todobackend.common.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

import java.io.IOException;

/**
 * 严格字符串反序列化器。
 *
 * <p>Jackson 默认会把数字、布尔值强制转换成字符串；用户接口要求字段类型错误返回 422，
 * 因此这里只接受 JSON 字符串和 null，其它类型直接抛出类型不匹配异常。</p>
 */
public class StrictStringDeserializer extends JsonDeserializer<String> {

    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonToken token = parser.currentToken();
        if (token == JsonToken.VALUE_STRING) {
            return parser.getText();
        }
        if (token == JsonToken.VALUE_NULL) {
            return null;
        }
        throw MismatchedInputException.from(parser, String.class, "expected a string value");
    }
}
