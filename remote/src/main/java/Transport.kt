package com.adikhandekar.streamy.remote

import java.net.*
import java.io.*
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.*
import java.util.Base64
import org.json.JSONObject

internal data class Pairing(val ip:String,val pin:String,val token:String) {
    init {
        require(ip.matches(Regex("""[0-9]{1,3}(\.[0-9]{1,3}){3}""")))
        require(ip.split('.').all { it.toInt() in 0..255 })
        require(InetAddress.getByName(ip).isSiteLocalAddress)
        require(listOf(pin,token).all { it.matches(Regex("[a-zA-Z0-9_-]{43}")) })
    }
    fun send(request:JSONObject):JSONObject {
        // Trust only the TV certificate scanned from its screen.
        val trust=object:X509TrustManager {
            override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain:Array<X509Certificate>,authType:String) { throw CertificateException() }
            override fun checkServerTrusted(chain:Array<X509Certificate>,authType:String) {
                if(chain.isEmpty() || !MessageDigest.isEqual(Base64.getUrlDecoder().decode(pin),
                    MessageDigest.getInstance("SHA-256").digest(chain.first().encoded))) throw CertificateException()
            }
        }
        val ctx=SSLContext.getInstance("TLS")
        ctx.init(null,arrayOf<TrustManager>(trust),null)
        val body=request.put("token",token).toString().toByteArray()
        require(body.size<=262144)
        (ctx.socketFactory.createSocket() as SSLSocket).use { socket ->
            socket.soTimeout=6500
            socket.enabledProtocols=arrayOf("TLSv1.2")
            socket.connect(InetSocketAddress(ip,45873),3500)
            socket.startHandshake()
            DataOutputStream(socket.outputStream).apply { writeInt(body.size); write(body); flush() }
            val input=DataInputStream(socket.inputStream)
            val size=input.readInt()
            require(size in 1..1048576)
            val response=ByteArray(size)
            input.readFully(response)
            return JSONObject(String(response,Charsets.UTF_8))
        }
    }
}
