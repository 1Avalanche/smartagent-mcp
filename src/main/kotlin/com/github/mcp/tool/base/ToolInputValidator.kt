package com.github.mcp.tool.base

object ToolInputValidator {

    fun validate(tool: Tool, input: ToolInput): ValidationResult {
        val missing = tool.parameters
            .filter { it.required }
            .filter { input.arguments[it.name].isNullOrBlank() }
            .map { it.name }
        return if (missing.isEmpty()) ValidationResult.Valid
        else ValidationResult.Invalid(missing)
    }
}

sealed class ValidationResult {
    object Valid : ValidationResult()
    data class Invalid(val missing: List<String>) : ValidationResult()
}
