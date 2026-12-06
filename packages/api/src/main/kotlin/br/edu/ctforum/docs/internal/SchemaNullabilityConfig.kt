package br.edu.ctforum.docs.internal

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.media.Schema
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springdoc.core.customizers.PropertyCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

private const val NULL = "null"
private const val SCHEMAS = "#/components/schemas/"

/** Marks a property between the two customizers: springdoc adds the Kotlin `null` after the first one ran. */
private const val OMITTED = "x-omitted-when-null"

/** Says in the spec what may be `null` in a body (AD-064). */
@Configuration
class SchemaNullabilityConfig {
    /** A property left out when null is never sent as `null`. */
    @Bean
    fun omittedWhenNull(): PropertyCustomizer =
        PropertyCustomizer { property, type ->
            val omitted =
                type.ctxAnnotations.orEmpty().any { it is JsonInclude && it.value == JsonInclude.Include.NON_NULL }
            if (omitted) property?.addExtension(OMITTED, true)
            property
        }

    /**
     * A required property of a request never admits `null`, although the Kotlin type does so that its absence answers
     * `validation_failed`. A response sends every property, so each one that may be null is required too.
     */
    @Bean
    fun nullability(): OpenApiCustomizer =
        OpenApiCustomizer { api ->
            val operations =
                api.paths
                    .orEmpty()
                    .values
                    .flatMap { it.readOperations() }
            val requests =
                operations
                    .flatMap {
                        it.requestBody
                            ?.content
                            ?.values
                            .orEmpty()
                    }.map { it.schema }
            val responses =
                operations
                    .flatMap { it.responses.values }
                    .flatMap { it.content?.values.orEmpty() }
                    .map { it.schema }
            reachable(api, requests).forEach {
                refuseNullWhereRequired(it)
                numberTheIntegerValues(it)
            }
            reachable(api, responses).forEach {
                dropNullOfOmitted(it)
                requireWhatMayBeNull(it)
            }
        }

    /** The named schemas [roots] lead to. `ProblemDetail` is written by hand and left as it is. */
    private fun reachable(
        api: OpenAPI,
        roots: List<Schema<*>?>,
    ): Collection<Schema<*>> {
        val found = mutableMapOf<String, Schema<*>>()
        val pending = ArrayDeque(roots.filterNotNull())
        while (pending.isNotEmpty()) {
            val schema = pending.removeFirst()
            val name = schema.`$ref`?.removePrefix(SCHEMAS)
            if (name != null) {
                val target = api.components.schemas[name]
                if (name != PROBLEM && target != null && found.put(name, target) == null) pending.add(target)
                continue
            }
            pending.addAll(schema.properties?.values.orEmpty())
            pending.addAll(schema.oneOf.orEmpty())
            schema.items?.let(pending::add)
            (schema.additionalProperties as? Schema<*>)?.let(pending::add)
        }
        return found.values
    }

    private fun refuseNullWhereRequired(schema: Schema<*>) {
        schema.required.orEmpty().forEach { name -> schema.properties[name]?.types?.remove(NULL) }
    }

    /** springdoc writes the `allowableValues` of an integer as strings. */
    @Suppress("UNCHECKED_CAST")
    private fun numberTheIntegerValues(schema: Schema<*>) {
        schema.properties.orEmpty().values.filter { it.types?.contains("integer") == true }.forEach { property ->
            val values = (property as Schema<Any?>).enum ?: return@forEach
            property.enum = values.map { (it as? String)?.toInt() ?: it }
        }
    }

    private fun dropNullOfOmitted(schema: Schema<*>) {
        schema.properties.orEmpty().forEach { (name, property) ->
            if (property.extensions?.remove(OMITTED) == null) return@forEach
            property.types?.remove(NULL)
            val others = property.oneOf?.filterNot { it.types?.contains(NULL) == true } ?: return@forEach
            // `oneOf` of one schema and `null` is that schema.
            schema.properties[name] = others.single()
        }
    }

    private fun requireWhatMayBeNull(schema: Schema<*>) {
        schema.properties.orEmpty().forEach { (name, property) ->
            if (!admitsNull(property)) return@forEach
            if (schema.required?.contains(name) != true) schema.addRequiredItem(name)
            allowNullValue(property)
        }
    }

    private fun admitsNull(property: Schema<*>): Boolean =
        property.types?.contains(NULL) == true || property.oneOf.orEmpty().any { it.types?.contains(NULL) == true }

    /** An `enum` restricts the value whatever the type says, so a nullable one lists `null`. */
    @Suppress("UNCHECKED_CAST")
    private fun allowNullValue(property: Schema<*>) {
        val values = (property as Schema<Any?>).enum ?: return
        if (null !in values) property.enum = values + null
    }
}
