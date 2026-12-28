package com.fileplus.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.github.junrar.Junrar
import net.lingala.zip4j.ZipFile
import java.io.File
import java.text.DecimalFormat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var listView: ListView
    private lateinit var titleView: TextView
    private lateinit var subView: TextView
    private lateinit var clipBar: LinearLayout
    private lateinit var clipText: TextView

    private lateinit var tabLocal: Button
    private lateinit var tabFtp: Button
    private lateinit var tabTools: Button

    private var mode = "LOCAL"
    private var currentDir: File = Environment.getExternalStorageDirectory()
    private var clipFile: File? = null
    private var clipIsMove = false

    private val ftp = FtpHelper()
    private var ftpConnected = false
    private val ioPool = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        listView = findViewById(R.id.mainListView)
        titleView = findViewById(R.id.toolbarTitle)
        subView = findViewById(R.id.toolbarSub)
        clipBar = findViewById(R.id.clipboardBar)
        clipText = findViewById(R.id.clipboardText)

        tabLocal = findViewById(R.id.tabLocal)
        tabFtp = findViewById(R.id.tabFtp)
        tabTools = findViewById(R.id.tabTools)

        tabLocal.setOnClickListener { switchMode("LOCAL") }
        tabFtp.setOnClickListener { switchMode("FTP") }
        tabTools.setOnClickListener { switchMode("TOOLS") }

        findViewById<TextView>(R.id.btnNewItem).setOnClickListener { showCreateMenu() }
        findViewById<Button>(R.id.btnPasteHere).setOnClickListener { pasteClipboard() }
        findViewById<Button>(R.id.btnCancelClip).setOnClickListener {
            clipFile = null
            clipBar.visibility = View.GONE
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (mode == "LOCAL") {
                    val root = Environment.getExternalStorageDirectory()
                    val parent = currentDir.parentFile
                    if (currentDir != root && parent != null && parent.canRead()) openLocalDir(parent)
                    else finish()
                } else if (mode == "FTP" && ftpConnected) {
                    ioPool.execute {
                        ftp.parentDir()
                        runOnUiThread { loadFtpDir() }
                    }
                } else finish()
            }
        })

        checkStoragePerm()
        switchMode("LOCAL")
    }

    private fun checkStoragePerm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun switchMode(newMode: String) {
        mode = newMode
        tabLocal.setTextColor(if (mode == "LOCAL") Color.parseColor("#58A6FF") else Color.parseColor("#8B949E"))
        tabFtp.setTextColor(if (mode == "FTP") Color.parseColor("#58A6FF") else Color.parseColor("#8B949E"))
        tabTools.setTextColor(if (mode == "TOOLS") Color.parseColor("#58A6FF") else Color.parseColor("#8B949E"))

        when (mode) {
            "LOCAL" -> openLocalDir(currentDir)
            "FTP" -> if (!ftpConnected) showFtpLoginDialog() else loadFtpDir()
            "TOOLS" -> showToolsTab()
        }
    }

    private fun openLocalDir(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        currentDir = dir
        titleView.text = "Файл++"
        subView.text = dir.absolutePath

        val files = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        val labels = files.map { f ->
            val icon = when {
                f.isDirectory -> "📁"
                f.extension.lowercase() == "apk" -> "🤖"
                f.extension.lowercase() in listOf("zip", "rar", "7z") -> "🗜"
                f.extension.lowercase() in listOf("kt", "java", "js", "py", "xml", "json", "sh", "txt") -> "📝"
                else -> "📄"
            }
            val meta = if (f.isDirectory) "${f.listFiles()?.size ?: 0} элементов" else fmt(f.length())
            "$icon  ${f.name}\n      $meta"
        }

        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun getView(pos: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val tv = super.getView(pos, convertView, parent) as TextView
                tv.setTextColor(Color.parseColor("#E6EDF3"))
                tv.textSize = 14f
                return tv
            }
        }
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, pos, _ ->
            val f = files[pos]
            if (f.isDirectory) openLocalDir(f) else showFileActions(f)
        }
        listView.setOnItemLongClickListener { _, _, pos, _ ->
            showFileActions(files[pos])
            true
        }
    }

    private fun showFileActions(f: File) {
        val opts = mutableListOf("Копировать", "Вырезать", "Переименовать", "Запаковать в ZIP", "Удалить")
        val ext = f.extension.lowercase()
        if (!f.isDirectory) {
            if (ext == "apk") {
                opts.add(0, "Установить APK")
                opts.add(1, "Открыть в APK / DEX Редакторе")
            } else if (ext == "zip") opts.add(0, "Распаковать ZIP")
            else if (ext == "rar") opts.add(0, "Распаковать RAR")
            else opts.add(0, "Открыть в Редакторе кода")
            if (ftpConnected) opts.add("Загрузить на FTP")
        }

        AlertDialog.Builder(this).setTitle(f.name).setItems(opts.toTypedArray()) { _, which ->
            when (opts[which]) {
                "Установить APK" -> installApk(f)
                "Открыть в APK / DEX Редакторе" -> startActivity(Intent(this, ApkEditorActivity::class.java).putExtra("apk_path", f.absolutePath))
                "Открыть в Редакторе кода" -> startActivity(Intent(this, CodeEditorActivity::class.java).putExtra("file_path", f.absolutePath))
                "Распаковать ZIP" -> { ZipFile(f).extractAll(File(f.parentFile, f.nameWithoutExtension).absolutePath); openLocalDir(currentDir) }
                "Распаковать RAR" -> { val d = File(f.parentFile, f.nameWithoutExtension).apply { mkdirs() }; Junrar.extract(f, d); openLocalDir(currentDir) }
                "Запаковать в ZIP" -> {
                    val out = File(f.parentFile, "${f.nameWithoutExtension}.zip")
                    if (f.isDirectory) ZipFile(out).addFolder(f) else ZipFile(out).addFile(f)
                    openLocalDir(currentDir)
                }
                "Копировать" -> setClip(f, false)
                "Вырезать" -> setClip(f, true)
                "Переименовать" -> renameDialog(f)
                "Удалить" -> { f.deleteRecursively(); openLocalDir(currentDir) }
                "Загрузить на FTP" -> ioPool.execute {
                    val ok = ftp.upload(f)
                    runOnUiThread { Toast.makeText(this, if (ok) "Загружено на FTP!" else "Ошибка FTP", Toast.LENGTH_SHORT).show() }
                }
            }
        }.show()
    }

    private fun installApk(apk: File) {
        val uri = FileProvider.getUriForFile(this, "com.fileplus.app.provider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun setClip(f: File, move: Boolean) {
        clipFile = f
        clipIsMove = move
        clipText.text = (if (move) "Вырезано: " else "Скопировано: ") + f.name
        clipBar.visibility = View.VISIBLE
    }

    private fun pasteClipboard() {
        val src = clipFile ?: return
        src.copyRecursively(File(currentDir, src.name), overwrite = true)
        if (clipIsMove) src.deleteRecursively()
        clipFile = null
        clipBar.visibility = View.GONE
        openLocalDir(currentDir)
    }

    private fun renameDialog(f: File) {
        val inp = EditText(this).apply { setText(f.name) }
        AlertDialog.Builder(this).setTitle("Новое имя").setView(inp)
            .setPositiveButton("OK") { _, _ -> f.renameTo(File(f.parentFile, inp.text.toString())); openLocalDir(currentDir) }.show()
    }

    private fun showCreateMenu() {
        val items = arrayOf("Новая папка", "Новый файл / скрипт (Редактор)", "Подключиться к FTP")
        AlertDialog.Builder(this).setItems(items) { _, i ->
            when (i) {
                0 -> {
                    val inp = EditText(this).apply { hint = "Имя папки" }
                    AlertDialog.Builder(this).setTitle("Создать папку").setView(inp)
                        .setPositiveButton("Создать") { _, _ -> File(currentDir, inp.text.toString()).mkdirs(); openLocalDir(currentDir) }.show()
                }
                1 -> startActivity(Intent(this, CodeEditorActivity::class.java))
                2 -> showFtpLoginDialog()
            }
        }.show()
    }

    private fun showFtpLoginDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10) }
        val hostInp = EditText(this).apply { hint = "Хост (напр. 192.168.1.5)" }
        val portInp = EditText(this).apply { hint = "Порт (21)"; setText("21") }
        val userInp = EditText(this).apply { hint = "Логин (anonymous)" }
        val passInp = EditText(this).apply { hint = "Пароль" }
        box.addView(hostInp); box.addView(portInp); box.addView(userInp); box.addView(passInp)

        AlertDialog.Builder(this).setTitle("Подключение к FTP").setView(box)
            .setPositiveButton("Войти") { _, _ ->
                val h = hostInp.text.toString().trim()
                val p = portInp.text.toString().toIntOrNull() ?: 21
                val u = userInp.text.toString().ifBlank { "anonymous" }
                val pw = passInp.text.toString()
                ioPool.execute {
                    try {
                        ftpConnected = ftp.connect(h, p, u, pw)
                        runOnUiThread {
                            if (ftpConnected) loadFtpDir()
                            else Toast.makeText(this, "Ошибка входа FTP", Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Exception) {
                        runOnUiThread { Toast.makeText(this, "FTP ошибка: ${e.message}", Toast.LENGTH_LONG).show() }
                    }
                }
            }.show()
    }

    private fun loadFtpDir() {
        ioPool.execute {
            val pwd = ftp.pwd()
            val files = ftp.listFiles()
            runOnUiThread {
                subView.text = "FTP: $pwd"
                val labels = files.map { (if (it.isDirectory) "📁 " else "📄 ") + "${it.name} (${fmt(it.size)})" }
                val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
                    override fun getView(pos: Int, v: View?, p: android.view.ViewGroup): View {
                        return (super.getView(pos, v, p) as TextView).apply { setTextColor(Color.WHITE) }
                    }
                }
                listView.adapter = adapter
                listView.setOnItemClickListener { _, _, pos, _ ->
                    val rf = files[pos]
                    if (rf.isDirectory) ioPool.execute { ftp.changeDir(rf.name); loadFtpDir() }
                    else {
                        AlertDialog.Builder(this).setTitle(rf.name)
                            .setItems(arrayOf("Скачать в Загрузки", "Удалить с сервера")) { _, w ->
                                ioPool.execute {
                                    if (w == 0) {
                                        val dl = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), rf.name)
                                        ftp.download(rf.name, dl)
                                        runOnUiThread { Toast.makeText(this, "Скачано в Download!", Toast.LENGTH_SHORT).show() }
                                    } else {
                                        ftp.delete(rf.name, rf.isDirectory)
                                        loadFtpDir()
                                    }
                                }
                            }.show()
                    }
                }
            }
        }
    }

    private fun showToolsTab() {
        subView.text = "Инструменты разработчика"
        val tools = listOf(
            "📝  Открыть Редактор кода / JS-Java компилятор",
            "🌐  Новое подключение к FTP-серверу",
            "📂  Перейти в папку Загрузки (Download)"
        )
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, tools) {
            override fun getView(pos: Int, v: View?, p: android.view.ViewGroup): View {
                return (super.getView(pos, v, p) as TextView).apply { setTextColor(Color.parseColor("#58A6FF")); textSize = 15f }
            }
        }
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, pos, _ ->
            when (pos) {
                0 -> startActivity(Intent(this, CodeEditorActivity::class.java))
                1 -> showFtpLoginDialog()
                2 -> { currentDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS); switchMode("LOCAL") }
            }
        }
    }

    private fun fmt(b: Long): String {
        if (b <= 0) return "0 Б"
        val u = arrayOf("Б", "КБ", "МБ", "ГБ", "ТБ")
        val g = (Math.log10(b.toDouble()) / Math.log10(1024.0)).toInt()
        return DecimalFormat("#,##0.#").format(b / Math.pow(1024.0, g.toDouble())) + " " + u[g]
    }
}
