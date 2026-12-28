package com.fileplus.app

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.mozilla.javascript.Context
import java.io.File

class CodeEditorActivity : AppCompatActivity() {

    private lateinit var editor: EditText
    private var targetFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D1117"))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(24, 16, 24, 16)
            gravity = Gravity.CENTER_VERTICAL
        }

        val path = intent.getStringExtra("file_path")
        targetFile = if (!path.isNullOrEmpty()) File(path) else null

        val title = TextView(this).apply {
            text = targetFile?.name ?: "Новый скрипт.js"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnRun = Button(this).apply {
            text = "▶ ЗАПУСК"
            setBackgroundColor(Color.parseColor("#238636"))
            setTextColor(Color.WHITE)
            setOnClickListener { runCode() }
        }

        val btnSave = Button(this).apply {
            text = "💾"
            setBackgroundColor(Color.parseColor("#1F6FEB"))
            setTextColor(Color.WHITE)
            setOnClickListener { saveFile() }
        }

        topBar.addView(title)
        topBar.addView(btnRun)
        topBar.addView(btnSave)

        editor = EditText(this).apply {
            setBackgroundColor(Color.parseColor("#0D1117"))
            setTextColor(Color.parseColor("#C9D1D9"))
            typeface = Typeface.MONOSPACE
            textSize = 14f
            gravity = Gravity.TOP or Gravity.START
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setText(
                if (targetFile != null && targetFile!!.exists()) targetFile!!.readText()
                else "// Встроенный JS / Java рантайм\nvar sum = 0;\nfor (var i = 1; i <= 10; i++) sum += i;\n'Результат: ' + sum;"
            )
        }

        root.addView(topBar)
        root.addView(editor)
        setContentView(root)
    }

    private fun saveFile() {
        val f = targetFile
        if (f != null) {
            f.writeText(editor.text.toString())
            Toast.makeText(this, "Сохранено: ${f.name}", Toast.LENGTH_SHORT).show()
        } else {
            val input = EditText(this).apply { hint = "Имя файла (напр. test.js)" }
            AlertDialog.Builder(this)
                .setTitle("Сохранить в Загрузки")
                .setView(input)
                .setPositiveButton("OK") { _, _ ->
                    val name = input.text.toString().ifBlank { "script.js" }
                    val out = File("/storage/emulated/0/Download", name)
                    out.writeText(editor.text.toString())
                    targetFile = out
                    Toast.makeText(this, "Сохранено в Download/$name", Toast.LENGTH_SHORT).show()
                }
                .show()
        }
    }

    private fun runCode() {
        val code = editor.text.toString()
        val ext = targetFile?.extension?.lowercase() ?: "js"
        try {
            val output = if (ext == "sh") {
                val proc = Runtime.getRuntime().exec(arrayOf("sh", "-c", code))
                proc.inputStream.bufferedReader().readText() + proc.errorStream.bufferedReader().readText()
            } else {
                val rhino = Context.enter()
                rhino.optimizationLevel = -1
                try {
                    val scope = rhino.initStandardObjects()
                    val res = rhino.evaluateString(scope, code, "Script", 1, null)
                    Context.toString(res)
                } finally {
                    Context.exit()
                }
            }
            AlertDialog.Builder(this)
                .setTitle("Консоль выполнения")
                .setMessage(output.ifBlank { "(Выполнено без вывода)" })
                .setPositiveButton("Закрыть", null)
                .show()
        } catch (e: Exception) {
            AlertDialog.Builder(this)
                .setTitle("Ошибка компиляции / запуска")
                .setMessage(e.toString())
                .setPositiveButton("ОК", null)
                .show()
        }
    }
}
