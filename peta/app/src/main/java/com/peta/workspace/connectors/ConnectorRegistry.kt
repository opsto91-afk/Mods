package com.peta.workspace.connectors

data class Connector(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val setupUrl: String
)

object ConnectorRegistry {
    fun all(): List<Connector> = listOf(
        Connector("github", "GitHub", "Dev", "Repos, issues, pull requests and Actions via API or MCP.", "https://github.com/settings/tokens"),
        Connector("gmail", "Gmail", "Google", "Read and draft email with a Google app password or OAuth.", "https://myaccount.google.com/apppasswords"),
        Connector("gdrive", "Google Drive", "Google", "Search and attach Drive files.", "https://console.cloud.google.com/apis/credentials"),
        Connector("notion", "Notion", "Productivity", "Pages and databases via Notion integration token.", "https://www.notion.so/profile/integrations"),
        Connector("canva", "Canva", "Design", "Open Canva designs and exports.", "https://www.canva.com/developers/"),
        Connector("stripe", "Stripe", "Business", "Payments, customers and invoices via restricted key.", "https://dashboard.stripe.com/apikeys"),
        Connector("slack", "Slack", "Chat", "Channels and messages via bot token.", "https://api.slack.com/apps"),
        Connector("linear", "Linear", "Dev", "Issues and projects.", "https://linear.app/settings/api"),
        Connector("figma", "Figma", "Design", "Read files and comments.", "https://www.figma.com/developers/api#access-tokens"),
        Connector("supabase", "Supabase", "Dev", "Database and storage.", "https://supabase.com/dashboard/account/tokens"),
        Connector("vercel", "Vercel", "Dev", "Deployments and projects.", "https://vercel.com/account/tokens"),
        Connector("cloudflare", "Cloudflare", "Dev", "Workers, DNS and R2.", "https://dash.cloudflare.com/profile/api-tokens"),
        Connector("telegram", "Telegram", "Chat", "Bot messages and notifications.", "https://core.telegram.org/bots#botfather"),
        Connector("discord", "Discord", "Chat", "Server bot integration.", "https://discord.com/developers/applications"),
        Connector("mcp", "Custom MCP", "MCP", "Any Model Context Protocol server URL.", "https://modelcontextprotocol.io"),
        Connector("openapi", "Custom OpenAPI", "API", "Add any REST API with an OpenAPI spec.", "https://spec.openapis.org/oas/latest.html")
    )
}
