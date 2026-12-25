package com.codr.app

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.os.Bundle
import android.util.Log
import com.codr.app.run.OutKind
import com.codr.app.run.Runners
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Only in debug builds: runs programs from a file on a phone or emulator, for tools/on_phone.py.
 *   adb shell am start -n com.codr.app/.JobsActivity --es language java
 * Reads jobs.json from the app's own files, [{ id, code, input, play }], and writes a line to results.jsonl for each.
 */
class JobsActivity : ComponentActivity() {
    private companion object { lateinit var runner: com.codr.app.run.CodeRunner }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { com.codr.app.run.Game.now?.let { com.codr.app.ui.GameView(it) } }
        val dir = filesDir
        val jobs = JSONArray(File(dir, "jobs.json").readText())
        val results = File(dir, "results.jsonl").apply { writeText("") }
        com.codr.app.run.Patience.times = intent.getIntExtra("patience", 1)
        // kept, or it could be cleaned up while everything is waiting for it
        runner = Runners(applicationContext).forLanguage(intent.getStringExtra("language")!!)!!
        MainScope().launch {
            val t0 = System.currentTimeMillis()
            runner.warmUp()
            results.appendText(JSONObject().put("id", "warm").put("ms", System.currentTimeMillis() - t0).toString() + "\n")
            for (i in 0 until jobs.length()) {
                val job = jobs.getJSONObject(i)
                val out = StringBuffer()
                val all = StringBuffer()
                val t = System.currentTimeMillis()
                if (job.has("stop")) android.os.Handler(mainLooper).postDelayed({ runner.stop() }, job.getLong("stop"))
                val sink = { k: OutKind, s: String -> if (k == OutKind.OUT) out.append(s); all.append(s); Unit }
                val ok = if (job.has("play")) runner.check(job.getString("code"), job.optString("input"), job.getString("play"), sink)
                else runner.run(job.getString("code"), job.optString("input"), sink)
                results.appendText(JSONObject().put("id", job.get("id")).put("ok", ok).put("out", out).put("all", all).put("ms", System.currentTimeMillis() - t).toString() + "\n")
                Log.i("codrjobs", "${job.get("id")} $ok")
            }
            results.appendText("{\"id\":\"end\"}\n")
        }
    }
}
