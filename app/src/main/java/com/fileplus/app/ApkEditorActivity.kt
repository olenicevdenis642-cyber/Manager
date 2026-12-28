package com.fileplus.app

import android.graphics.Color
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.android.apksig.ApkSigner
import net.lingala.zip4j.ZipFile
import org.jf.dexlib2.DexFileFactory
import org.jf.dexlib2.Opcodes
import java.io.File
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date
import java.math.BigInteger
import javax.security.auth.x500.X500Principal

class ApkEditorActivity : AppCompatActivity() {

    private lateinit var apkFile: File
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val path = intent.getStringExtra("apk_path") ?: ""
        apkFile = File(path)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121417"))
            setPadding(24, 24, 24, 24)
        }

        val title = TextView(this).apply {
            text = "🛠 APK / DEX Редактор: ${apkFile.name}"
            setTextColor(Color.WHITE)
            textSize = 17f
        }

        val btnInspectDex = Button(this).apply {
            text = "1. Просмотр классов classes.dex (DEX)"
            setOnClickListener { inspectDex() }
        }

        val btnExtractApk = Button(this).apply {
            text = "2. Распаковать APK (ресурсы + манифест + dex)"
            setOnClickListener { extractApk() }
        }

        val btnSignApk = Button(this).apply {
            text = "3. Переподписать APK (V1/V2 Signature)"
            setOnClickListener { signApk() }
        }

        logView = TextView(this).apply {
            setTextColor(Color.parseColor("#8B949E"))
            textSize = 12f
            setPadding(0, 20, 0, 0)
            text = "Файл: ${apkFile.absolutePath}\nРазмер: ${apkFile.length() / 1024} КБ"
        }

        val scroll = ScrollView(this).apply { addView(logView) }

        root.addView(title)
        root.addView(btnInspectDex)
        root.addView(btnExtractApk)
        root.addView(btnSignApk)
        root.addView(scroll)
        setContentView(root)
    }

    private fun inspectDex() {
        try {
            val dex = DexFileFactory.loadDexFile(apkFile, Opcodes.getDefault())
            val classes = dex.classes.map { "${it.type} (методов: ${it.methods.count()})" }.sorted()
            logView.text = "Найдено классов в DEX: ${classes.size}\n\n" + classes.take(150).joinToString("\n")
        } catch (e: Exception) {
            logView.text = "Ошибка чтения DEX: ${e.message}"
        }
    }

    private fun extractApk() {
        try {
            val outDir = File(apkFile.parentFile, "${apkFile.nameWithoutExtension}_src")
            ZipFile(apkFile).extractAll(outDir.absolutePath)
            logView.text = "APK успешно распакован в:\n${outDir.absolutePath}\n\nТеперь вы можете править файлы внутри и пересобрать ZIP -> APK."
        } catch (e: Exception) {
            logView.text = "Ошибка распаковки: ${e.message}"
        }
    }

    private fun signApk() {
        try {
            val signedOut = File(apkFile.parentFile, "${apkFile.nameWithoutExtension}_signed.apk")
            val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
            val kp = kpg.generateKeyPair()
            val cert = SelfSignedCert.generate(kp)
            val signerConfig = ApkSigner.SignerConfig.Builder("FilePlusKey", kp.private, listOf(cert)).build()
            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(apkFile)
                .setOutputApk(signedOut)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .build()
                .sign()
            logView.text = "✅ APK успешно подписан!\nНовый файл: ${signedOut.name}\nГотов к установке через проводник."
        } catch (e: Exception) {
            logView.text = "Ошибка подписи APK: ${e.message}"
        }
    }
}
