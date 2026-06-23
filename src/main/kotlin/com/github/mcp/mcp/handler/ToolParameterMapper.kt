package com.github.mcp.mcp.handler

import com.github.mcp.tool.base.ToolParameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object ToolParameterMapper {

    fun toInputSchema(parameters: List<ToolParameter>): JsonObject {
        val properties = parameters.associate { param ->
            param.name to JsonObject(
                mapOf(
                    "type" to JsonPrimitive(param.type),
                    "description" to JsonPrimitive(param.description),
                ),
            )
        }

        val required = parameters.filter { it.required }.map { JsonPrimitive(it.name) }

        return JsonObject(
            buildMap {
                put("type", JsonPrimitive("object"))
                put("properties", JsonObject(properties))
                if (required.isNotEmpty()) {
                    put("required", JsonArray(required))
                }
            },
        )
    }
}
