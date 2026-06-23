package com.github.mcp.github.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Repository(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val owner: Owner,
    val description: String? = null,
    val private: Boolean,
    val fork: Boolean,
    @SerialName("html_url") val htmlUrl: String,
    @SerialName("stargazers_count") val stargazersCount: Int,
    @SerialName("forks_count") val forksCount: Int,
    val language: String? = null,
    @SerialName("open_issues_count") val openIssuesCount: Int,
    @SerialName("default_branch") val defaultBranch: String,
)
