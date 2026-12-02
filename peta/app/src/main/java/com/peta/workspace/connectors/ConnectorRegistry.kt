package com.peta.workspace.connectors

enum class ConnectorKind { API_KEY, WEB_LOGIN, MCP }

data class Connector(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val kind: ConnectorKind,
    val setupUrl: String = "",
    val webUrl: String = "",
    val keyHint: String = "API key",
    val color: Long = 0xFF888888,
    val initials: String = "C"
)

object ConnectorRegistry {
    val categories = listOf(
        "All", "Communication", "Productivity", "Dev", "Design", "Business", "Chat", "MCP"
    )

    fun all(): List<Connector> = listOf(
        Connector("gmail", "Gmail", "Communication", "Draft replies, summarize threads, and search your inbox", ConnectorKind.WEB_LOGIN, webUrl = "https://mail.google.com", color = 0xFFEA4335, initials = "M"),
        Connector("gdrive", "Google Drive", "Productivity", "Search, read, and upload files instantly", ConnectorKind.WEB_LOGIN, webUrl = "https://drive.google.com", color = 0xFF34A853, initials = "D"),
        Connector("gsheets", "Google Sheets", "Productivity", "Read, analyze, and update your spreadsheets", ConnectorKind.WEB_LOGIN, webUrl = "https://sheets.google.com", color = 0xFF188038, initials = "S"),
        Connector("gcalendar", "Google Calendar", "Productivity", "Manage your schedule and coordinate meetings", ConnectorKind.WEB_LOGIN, webUrl = "https://calendar.google.com", color = 0xFF4285F4, initials = "31"),
        Connector("gdocs", "Google Docs", "Productivity", "Edit, comment on, and summarize your documents", ConnectorKind.WEB_LOGIN, webUrl = "https://docs.google.com", color = 0xFF1A73E8, initials = "D"),
        Connector("microsoft365", "Microsoft 365", "Productivity", "Access SharePoint, OneDrive, Outlook, and Teams", ConnectorKind.WEB_LOGIN, webUrl = "https://www.microsoft.com/microsoft-365", color = 0xFFD83B01, initials = "M"),
        Connector("github", "GitHub", "Dev", "Repos, files, issues and pull requests", ConnectorKind.API_KEY, setupUrl = "https://github.com/settings/tokens", keyHint = "Personal access token (ghp_...)", color = 0xFF24292F, initials = "G"),
        Connector("notion", "Notion", "Productivity", "Search and read your pages and databases", ConnectorKind.API_KEY, setupUrl = "https://www.notion.so/profile/integrations", keyHint = "Integration token (secret_...)", color = 0xFF000000, initials = "N"),
        Connector("canva", "Canva", "Design", "Search, create, autofill, and export Canva designs", ConnectorKind.API_KEY, setupUrl = "https://www.canva.com/developers/", keyHint = "Canva Connect API token", color = 0xFF00C4CC, initials = "C"),
        Connector("stripe", "Stripe", "Business", "Payments, customers and invoices", ConnectorKind.API_KEY, setupUrl = "https://dashboard.stripe.com/apikeys", keyHint = "Restricted secret key (sk_...)", color = 0xFF635BFF, initials = "S"),
        Connector("slack", "Slack", "Chat", "Read channels and messages", ConnectorKind.API_KEY, setupUrl = "https://api.slack.com/apps", keyHint = "Bot token (xoxb-...)", color = 0xFF4A154B, initials = "S"),
        Connector("linear", "Linear", "Dev", "Issues and projects", ConnectorKind.API_KEY, setupUrl = "https://linear.app/settings/api", keyHint = "API key", color = 0xFF5E6AD2, initials = "L"),
        Connector("figma", "Figma", "Design", "Read files and comments", ConnectorKind.API_KEY, setupUrl = "https://www.figma.com/developers/api#access-tokens", keyHint = "Personal access token", color = 0xFFA259FF, initials = "F"),
        Connector("supabase", "Supabase", "Dev", "Database and storage", ConnectorKind.API_KEY, setupUrl = "https://supabase.com/dashboard/account/tokens", keyHint = "Access token", color = 0xFF3ECF8E, initials = "S"),
        Connector("vercel", "Vercel", "Dev", "Deployments and projects", ConnectorKind.API_KEY, setupUrl = "https://vercel.com/account/tokens", keyHint = "Bearer token", color = 0xFF000000, initials = "V"),
        Connector("cloudflare", "Cloudflare", "Dev", "Workers, DNS and R2", ConnectorKind.API_KEY, setupUrl = "https://dash.cloudflare.com/profile/api-tokens", keyHint = "API token", color = 0xFFF48120, initials = "C"),
        Connector("telegram", "Telegram", "Chat", "Send bot messages and notifications", ConnectorKind.API_KEY, setupUrl = "https://core.telegram.org/bots#botfather", keyHint = "Bot token", color = 0xFF229ED9, initials = "T"),
        Connector("discord", "Discord", "Chat", "Server bot integration", ConnectorKind.API_KEY, setupUrl = "https://discord.com/developers/applications", keyHint = "Bot token", color = 0xFF5865F2, initials = "D"),
        Connector("mcp", "Custom MCP", "MCP", "Any Model Context Protocol server URL", ConnectorKind.MCP, setupUrl = "https://modelcontextprotocol.io", color = 0xFF888888, initials = "M")
    )

    fun byId(id: String) = all().firstOrNull { it.id == id }
}
