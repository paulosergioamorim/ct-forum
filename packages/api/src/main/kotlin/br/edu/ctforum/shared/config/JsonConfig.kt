package br.edu.ctforum.shared.config

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.core.JsonParser
import tools.jackson.core.JsonToken
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.MapperFeature
import tools.jackson.databind.ValueDeserializer
import tools.jackson.databind.cfg.CoercionAction
import tools.jackson.databind.cfg.CoercionInputShape
import tools.jackson.databind.cfg.EnumFeature
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.type.LogicalType

/**
 * A value of another type in a request body is refused with 400 `validation_failed`, as `openapi.json` says. By default
 * Jackson converts it: `false` becomes the text "false", `0` becomes `false`, and `""` becomes no id at all.
 */
@Configuration(proxyBeanMethods = false)
class JsonConfig {
    @Bean
    fun strictTypes() =
        JsonMapperBuilderCustomizer { mapper ->
            mapper.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            mapper.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            mapper.enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            // A UUID is one of the "other scalars".
            mapper.withCoercionConfig(LogicalType.OtherScalar) { it.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail) }
            mapper.addModule(SimpleModule().addDeserializer(String::class.java, TextDeserializer()))
        }
}

/** Also refuses the character U+0000, which Postgres cannot store. */
private class TextDeserializer : ValueDeserializer<String>() {
    override fun deserialize(
        parser: JsonParser,
        context: DeserializationContext,
    ): String {
        if (!parser.hasToken(JsonToken.VALUE_STRING)) return context.handleUnexpectedToken(String::class.java, parser) as String
        val text = parser.string
        if ('\u0000' in text) context.reportInputMismatch<String>(String::class.java, "The text holds the character U+0000.")
        return text
    }
}
