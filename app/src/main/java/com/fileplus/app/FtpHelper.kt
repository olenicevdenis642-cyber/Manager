package com.fileplus.app

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyPair
import java.security.Signature
import java.security.cert.X509Certificate
import java.util.Date

class FtpHelper {
    val client = FTPClient()

    fun connect(host: String, port: Int, user: String, pass: String): Boolean {
        if (client.isConnected) client.disconnect()
        client.controlEncoding = "UTF-8"
        client.connect(host, port)
        val ok = client.login(user, pass)
        if (ok) {
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)
        }
        return ok
    }

    fun listFiles(): List<FTPFile> = client.listFiles().toList()

    fun changeDir(name: String): Boolean = client.changeWorkingDirectory(name)

    fun parentDir(): Boolean = client.changeToParentDirectory()

    fun pwd(): String = client.printWorkingDirectory() ?: "/"

    fun download(remoteName: String, localFile: File): Boolean {
        FileOutputStream(localFile).use { out ->
            return client.retrieveFile(remoteName, out)
        }
    }

    fun upload(localFile: File): Boolean {
        FileInputStream(localFile).use { inp ->
            return client.storeFile(localFile.name, inp)
        }
    }

    fun delete(remoteName: String, isDir: Boolean): Boolean =
        if (isDir) client.removeDirectory(remoteName) else client.deleteFile(remoteName)
}

object SelfSignedCert {
    fun generate(kp: KeyPair): X509Certificate {
        val certGenClass = Class.forName("sun.security.x509.X509CertImpl")
        val infoClass = Class.forName("sun.security.x509.X509CertInfo")
        val info = infoClass.getDeclaredConstructor().newInstance()
        val now = Date()
        val to = Date(now.time + 3650L * 86400000L)
        val validity = Class.forName("sun.security.x509.CertificateValidity").getConstructor(Date::class.java, Date::class.java).newInstance(now, to)
        val owner = Class.forName("sun.security.x509.X500Name").getConstructor(String::class.java).newInstance("CN=FilePlus")
        val algo = Class.forName("sun.security.x509.AlgorithmId").getMethod("get", String::class.java).invoke(null, "SHA256withRSA")
        val setM = infoClass.getMethod("set", String::class.java, Any::class.java)
        setM.invoke(info, "validity", validity)
        setM.invoke(info, "serialNumber", Class.forName("sun.security.x509.CertificateSerialNumber").getConstructor(Int::class.javaPrimitiveType).newInstance(12345))
        setM.invoke(info, "subject", owner)
        setM.invoke(info, "issuer", owner)
        setM.invoke(info, "key", Class.forName("sun.security.x509.CertificateX509Key").getConstructor(java.security.PublicKey::class.java).newInstance(kp.public))
        setM.invoke(info, "version", Class.forName("sun.security.x509.CertificateVersion").getConstructor(Int::class.javaPrimitiveType).newInstance(2))
        setM.invoke(info, "algorithmID", Class.forName("sun.security.x509.CertificateAlgorithmId").getConstructor(algo.javaClass).newInstance(algo))
        val cert = certGenClass.getConstructor(infoClass).newInstance(info) as X509Certificate
        certGenClass.getMethod("sign", java.security.PrivateKey::class.java, String::class.java).invoke(cert, kp.private, "SHA256withRSA")
        return cert
    }
}
