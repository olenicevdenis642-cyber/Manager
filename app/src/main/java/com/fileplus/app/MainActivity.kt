package com.fileplus.app

import android.accounts.AccountManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import net.lingala.zip4j.ZipFile
import java.io.File
import java.text.DecimalFormat

data class TileItem(val title: String, val subtitle: String, val iconRes: Int, val actionId: String)

class MainActivity : AppCompatActivity() {

    private lateinit var gridRecycler: RecyclerView
    private lateinit var fileListView: ListView
    private lateinit var toolbarTitle: TextView
    private lateinit var btnBack: TextView
    private var currentDir: File? = null
    private var googleAcc: String? = null

    private val accLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            val name = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!name.isNullOrEmpty()) {
                googleAcc = name
                Toast.makeText(this, "Подключен: $name", Toast.LENGTH_LONG).show()
                loadDashboard()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        gridRecycler = findViewById(R.id.gridRecycler)
        fileListView = findViewById(R.id.fileListView)
        toolbarTitle = findViewById(R.id.toolbarTitle)
        btnBack = findViewById(R.id.btnBack)
        gridRecycler.layoutManager = GridLayoutManager(this, 3)

        btnBack.setOnClickListener { if (currentDir != null) navigateUp() }
        findViewById<TextView>(R.id.btnCloudQuick).setOnClickListener { pickGoogle() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentDir != null) navigateUp() else finish()
            }
        })
        checkStorage()
    }

    override fun onResume() {
        super.onResume()
        if (currentDir == null) loadDashboard()
    }

    private fun checkStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun loadDashboard() {
        currentDir = null
        toolbarTitle.text = "Файловый менеджер+"
        btnBack.text = "☰"
        gridRecycler.visibility = View.VISIBLE
        fileListView.visibility = View.GONE

        val root = Environment.getExternalStorageDirectory()
        val stat = StatFs(root.path)
        val total = stat.blockCountLong * stat.blockSizeLong
        val used = total - (stat.availableBlocksLong * stat.blockSizeLong)
        val pct = if (total > 0) ((used * 100) / total).toInt() else 0
        val dlCount = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).listFiles()?.size ?: 0
        val cloudTxt = googleAcc?.substringBefore("@") ?: "Выбрать акк"

        val items = listOf(
            TileItem("Основная па...", "${fmt(used)} / ${fmt(total)}", android.R.drawable.ic_menu_save, "internal"),
            TileItem("Загрузки", "$dlCount файлов", android.R.drawable.stat_sys_download_done, "downloads"),
            TileItem("Анализ места", "$pct% занято", android.R.drawable.ic_menu_info_details, "analyze"),
            TileItem("Фото", "Камера и скрины", android.R.drawable.ic_menu_gallery, "photos"),
            TileItem("Аудио", "Музыка", android.R.drawable.ic_btn_speak_now, "audio"),
            TileItem("Видео", "Фильмы и клипы", android.R.drawable.ic_menu_slideshow, "video"),
            TileItem("Документы", "PDF, DOC, TXT", android.R.drawable.ic_menu_edit, "docs"),
            TileItem("Программы", "APK файлы", android.R.drawable.sym_def_app_icon, "apks"),
            TileItem("Новые файлы", "Недавние", android.R.drawable.ic_menu_recent_history, "recent"),
            TileItem("Облако", cloudTxt, android.R.drawable.ic_menu_upload, "cloud"),
            TileItem("Удаленные...", "FTP / SMB", android.R.drawable.ic_menu_share, "remote"),
            TileItem("Доступ из се...", "Локальная сеть", android.R.drawable.ic_menu_compass, "network")
        )

        gridRecycler.adapter = TileAdapter(items) { item ->
            when (item.actionId) {
                "internal" -> openDir(root)
                "downloads" -> openDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
                "photos" -> openDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM))
                "audio" -> openDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC))
                "video" -> openDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES))
                "docs" -> openDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS))
                "apks" -> showFiltered(root, listOf("apk"))
                "recent" -> showRecent(root)
                "cloud" -> pickGoogle()
                "analyze" -> AlertDialog.Builder(this).setTitle("Память").setMessage("Всего: ${fmt(total)}\nЗанято: ${fmt(used)} ($pct%)").setPositiveButton("ОК", null).show()
                else -> Toast.makeText(this, "Раздел «${item.title}»", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pickGoogle() {
        accLauncher.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), false, null, null, null, null))
    }

    private fun openDir(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        currentDir = dir
        toolbarTitle.text = dir.name
        btnBack.text = "←"
        gridRecycler.visibility = View.GONE
        fileListView.visibility = View.VISIBLE
        showFiles(dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList())
    }

    private fun showFiltered(root: File, exts: List<String>) {
        currentDir = root
        toolbarTitle.text = "Программы (APK)"
        btnBack.text = "←"
        gridRecycler.visibility = View.GONE
        fileListView.visibility = View.VISIBLE
        val found = mutableListOf<File>()
        root.walkTopDown().maxDepth(4).forEach { if (it.isFile && exts.contains(it.extension.lowercase())) found.add(it) }
        showFiles(found)
    }

    private fun showRecent(root: File) {
        currentDir = root
        toolbarTitle.text = "Новые файлы"
        btnBack.text = "←"
        gridRecycler.visibility = View.GONE
        fileListView.visibility = View.VISIBLE
        val found = mutableListOf<File>()
        root.walkTopDown().maxDepth(3).forEach { if (it.isFile && !it.name.startsWith(".")) found.add(it) }
        showFiles(found.sortedByDescending { it.lastModified() }.take(50))
    }

    private fun showFiles(files: List<File>) {
        val labels = files.map { (if (it.isDirectory) "📁 " else "📄 ") + "${it.name} (${fmt(it.length())})" }
        fileListView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
        fileListView.setOnItemClickListener { _, _, pos, _ ->
            val f = files[pos]
            if (f.isDirectory) openDir(f)
            else if (f.extension.lowercase() == "zip") {
                ZipFile(f).extractAll(File(f.parentFile, f.nameWithoutExtension).absolutePath)
                Toast.makeText(this, "Распаковано!", Toast.LENGTH_SHORT).show()
                currentDir?.let { openDir(it) }
            }
        }
    }

    private fun navigateUp() {
        val root = Environment.getExternalStorageDirectory()
        val p = currentDir?.parentFile
        if (currentDir == null || currentDir == root || p == null || !p.canRead()) loadDashboard() else openDir(p)
    }

    private fun fmt(b: Long): String {
        if (b <= 0) return "0 Б"
        val u = arrayOf("Б", "КБ", "МБ", "ГБ", "ТБ")
        val g = (Math.log10(b.toDouble()) / Math.log10(1024.0)).toInt()
        return DecimalFormat("#,##0.#").format(b / Math.pow(1024.0, g.toDouble())) + " " + u[g]
    }
}

class TileAdapter(private val items: List<TileItem>, private val onClick: (TileItem) -> Unit) : RecyclerView.Adapter<TileAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.tileIcon)
        val title: TextView = v.findViewById(R.id.tileTitle)
        val sub: TextView = v.findViewById(R.id.tileSub)
    }
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_tile, p, false))
    override fun onBindViewHolder(h: VH, p: Int) {
        val item = items[p]
        h.icon.setImageResource(item.iconRes)
        h.title.text = item.title
        h.sub.text = item.subtitle
        h.itemView.setOnClickListener { onClick(item) }
    }
    override fun getItemCount() = items.size
}
