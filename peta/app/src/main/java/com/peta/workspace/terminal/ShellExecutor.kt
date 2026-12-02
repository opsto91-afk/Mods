package com.peta.workspace.terminal

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import com.peta.workspace.core.PetaPaths
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

object ShellExecutor {
    private const val PREFS = "peta_terminal"
    private const val KEY_URL = "termux_url"
    private const val KEY_TOKEN = "termux_token"

    enum class Engine(val label: String) {
        AUTO("Auto"),
        BUILTIN_SH("Android shell"),
        TERMUX_BRIDGE("Termux bridge")
    }

    data class CmdResult(
        val command: String,
        val engineUsed: String,
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val durationMs: Long,
        val timedOut: Boolean = false
    ) {
        fun formattedOutput(maxChars: Int = 24_000): String {
            val combined = buildString {
                if (stdout.isNotBlank()) append(stdout.trimEnd())
                if (stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("[stderr]\n").append(stderr.trimEnd())
                }
                if (isEmpty()) append("(no output)")
                if (timedOut) append("\n[TIMEOUT]")
            }
            return if (combined.length <= maxChars) combined
            else combined.take(maxChars / 2) + "\n…[${combined.length - maxChars} chars omitted]…\n" + combined.takeLast(maxChars / 2)
        }
    }

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(900, TimeUnit.MILLISECONDS)
        .readTimeout(1600, TimeUnit.MILLISECONDS).build()

    fun getTermuxUrl(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_URL, "http://127.0.0.1:8765")?.trimEnd('/').orEmpty()
        .ifBlank { "http://127.0.0.1:8765" }

    fun setTermuxUrl(c: Context, url: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putString(KEY_URL, url.trim().trimEnd('/')).apply()

    fun getTermuxToken(c: Context): String {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var t = p.getString(KEY_TOKEN, null)
        if (t.isNullOrBlank()) {
            t = "peta_" + UUID.randomUUID().toString().replace("-", "").take(20)
            p.edit().putString(KEY_TOKEN, t).apply()
        }
        return t
    }

    fun isTermuxInstalled(c: Context): Boolean = try {
        c.packageManager.getPackageInfo("com.termux", 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    suspend fun pingTermuxBridge(c: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("${getTermuxUrl(c)}/health")
                .header("X-Peta-Token", getTermuxToken(c)).get().build()
            probeClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun execute(
        c: Context,
        command: String,
        engine: Engine = Engine.AUTO,
        timeoutSecs: Int = 30
    ): CmdResult = withContext(Dispatchers.IO) {
        val timeout = timeoutSecs.coerceIn(2, 300)
        val cwd = PetaPaths.defaultWorkspace(c)
        val useTermux = when (engine) {
            Engine.TERMUX_BRIDGE -> true
            Engine.BUILTIN_SH -> false
            Engine.AUTO -> pingTermuxBridge(c)
        }
        if (useTermux) {
            runViaTermux(c, command, cwd, timeout)?.let { return@withContext it }
            if (engine == Engine.TERMUX_BRIDGE) return@withContext CmdResult(
                command, "Termux bridge (offline)", 127, "",
                "Termux bridge is not running. Open CMD and run the one-line setup.", 0
            )
        }
        runBuiltin(command, cwd, timeout)
    }

    private fun runBuiltin(command: String, cwd: File, timeoutSecs: Int): CmdResult {
        val start = System.currentTimeMillis()
        return try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
            pb.directory(cwd)
            val env = pb.environment()
            val path = env["PATH"].orEmpty()
            if ("/system/bin" !in path) env["PATH"] = "/system/bin:/system/xbin:$path"
            env["HOME"] = cwd.absolutePath
            env["WORKSPACE"] = cwd.absolutePath
            val proc = pb.start()
            val out = StringBuilder(); val err = StringBuilder()
            val tOut = Thread { proc.inputStream.bufferedReader().forEachLine { out.appendLine(it) } }
            val tErr = Thread { proc.errorStream.bufferedReader().forEachLine { err.appendLine(it) } }
            tOut.start(); tErr.start()
            val finished = proc.waitFor(timeoutSecs.toLong(), TimeUnit.SECONDS)
            if (!finished) proc.destroyForcibly()
            tOut.join(500); tErr.join(500)
            CmdResult(
                command, "Android shell", if (finished) proc.exitValue() else 124,
                out.toString(), err.toString(), System.currentTimeMillis() - start, !finished
            )
        } catch (t: Throwable) {
            CmdResult(command, "Android shell", 1, "", t.message ?: "error", System.currentTimeMillis() - start)
        }
    }

    private fun runViaTermux(c: Context, command: String, cwd: File, timeoutSecs: Int): CmdResult? {
        val start = System.currentTimeMillis()
        return try {
            val payload = JSONObject().apply {
                put("command", command); put("cwd", cwd.absolutePath); put("timeout", timeoutSecs)
            }
            val req = Request.Builder().url("${getTermuxUrl(c)}/exec")
                .header("X-Peta-Token", getTermuxToken(c))
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            val client = OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout((timeoutSecs + 8).toLong(), TimeUnit.SECONDS).build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return null
                val body = JSONObject(r.body?.string().orEmpty())
                CmdResult(
                    command, "Termux",
                    body.optInt("exitCode", 0),
                    body.optString("stdout"),
                    body.optString("stderr"),
                    System.currentTimeMillis() - start,
                    body.optBoolean("timedOut", false)
                )
            }
        } catch (_: Throwable) { null }
    }

    fun generateTermuxBridgeCommand(c: Context): String {
        val token = getTermuxToken(c)
        return "pkg install -y python && cat > ~/peta_bridge.py <<'PYEOF'\n" +
            TERMUX_BRIDGE_PY.replace("__TOKEN__", token) +
            "\nPYEOF\nnohup python ~/peta_bridge.py >/dev/null 2>&1 &"
    }

    fun generateLocalAiTermuxCommand(): String =
        "pkg install -y llama-cpp && llama-server -m ~/models/model.gguf --host 127.0.0.1 --port 8080"

    fun launchBridgeViaTermuxIntent(c: Context): Boolean = runCatching {
        val intent = Intent("com.termux.RUN_COMMAND").apply {
            setPackage("com.termux")
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", generateTermuxBridgeCommand(c)))
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        c.startActivity(intent)
        true
    }.getOrDefault(false)

    val TERMUX_BRIDGE_PY = """
import http.server, json, subprocess, os
TOKEN = "__TOKEN__"
class H(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args): pass
    def _auth(self):
        if self.headers.get("X-Peta-Token") != TOKEN:
            self.send_response(403); self.end_headers(); return False
        return True
    def do_GET(self):
        if not self._auth(): return
        self.send_response(200); self.send_header("Content-Type","application/json"); self.end_headers()
        self.wfile.write(b'{"ok":true}')
    def do_POST(self):
        if not self._auth(): return
        n = int(self.headers.get("Content-Length", 0))
        data = json.loads(self.rfile.read(n) or b"{}")
        cmd = data.get("command", "")
        cwd = data.get("cwd") or os.path.expanduser("~")
        timeout = int(data.get("timeout", 30))
        try:
            p = subprocess.run(["bash", "-lc", cmd], cwd=cwd, capture_output=True, text=True, timeout=timeout)
            out = {"exitCode": p.returncode, "stdout": p.stdout, "stderr": p.stderr, "timedOut": False}
        except subprocess.TimeoutExpired as e:
            out = {"exitCode": 124, "stdout": e.stdout or "", "stderr": e.stderr or "", "timedOut": True}
        body = json.dumps(out).encode()
        self.send_response(200); self.send_header("Content-Type","application/json")
        self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)
http.server.HTTPServer(("127.0.0.1", 8765), H).serve_forever()
""".trimIndent()
}
