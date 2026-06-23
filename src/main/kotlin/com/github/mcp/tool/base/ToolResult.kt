package com.github.mcp.tool.base

sealed class ToolResult {
    data class Success(val content: String) : ToolResult()
    data class Error(val message: String, val code: ErrorCode = ErrorCode.INTERNAL_ERROR) : ToolResult()
}

enum class ErrorCode {
    INTERNAL_ERROR,
    INVALID_PARAMS,
    NOT_FOUND,
    UNAUTHORIZED,
    RATE_LIMITED,
}
