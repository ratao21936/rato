package com.ratovr.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.*
import com.ratovr.app.vrroom.VrRoomActivity
import java.net.Inet4Address
import java.net.NetworkInterface

/** Tela inicial sem PC: um celular é o headset e até dois são os controles, pela mesma rede Wi-Fi. */
class SoloActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var found: TextView
    private lateinit var myIp: TextView
    private lateinit var folder: TextView
    private lateinit var allow: Button
    private var headset = true

    private val tick = object : Runnable {
        override fun run() {
            myIp.text = localIps()
            found.text = line(false, "Direita") + "\n" + line(true, "Esquerda")
            ui.postDelayed(this, 700)
        }
    }

    private fun line(left: Boolean, name: String): String {
        val c = ControllerHub.hand(left)
        return if (c.active()) "🟢  $name: ${c.source}" else "🔴  $name: aguardando"
    }

    private fun localIps(): String = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.filter { it is Inet4Address && it.isSiteLocalAddress }
            .joinToString(" ou ") { it.hostAddress ?: "" }.ifEmpty { "sem rede Wi-Fi" }
    } catch (e: Exception) { "indisponível" }

    private fun LinearLayout.put(v: View, top: Int = 10) =
        addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(context, top) })

    private fun toggle(t: String, value: Boolean) = Switch(this).apply { text = t; textSize = 15f; setTextColor(Color.WHITE); isChecked = value }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = getSharedPreferences("solo", MODE_PRIVATE)
        val ctl = getSharedPreferences("ratovr_ctl", MODE_PRIVATE)
        headset = store.getBoolean("headset", true)

        val hmd = Ui.section(this, "🥽", "Headset", "Digite o IP abaixo nos celulares de controle")
        myIp = Ui.label(this, "", 26f, Color.WHITE)
        found = Ui.label(this, "", 15f, Color.WHITE)
        val hands = toggle("Mãos pela câmera", store.getBoolean("hands", false))
        val mixed = toggle("Realidade mista", store.getBoolean("mixed", false))
        hmd.put(myIp); hmd.put(found); hmd.put(hands); hmd.put(mixed)
        hmd.put(Ui.button(this, "Abrir Sala VR", primary = true) {
            store.edit().putBoolean("hands", hands.isChecked).putBoolean("mixed", mixed.isChecked).apply()
            RatoFiles.log(this, "abrindo Sala VR: maos=${hands.isChecked} mista=${mixed.isChecked}")
            startActivity(Intent(this, VrRoomActivity::class.java).putExtra("hands", hands.isChecked).putExtra("mixed", mixed.isChecked))
        }, 16)

        val pad = Ui.section(this, "🕹", "Controle", "Este celular vira uma das mãos")
        fun handLabel() = "Trocar mão — Atual: " + if (ctl.getBoolean("left", false)) "Esquerda" else "Direita"
        lateinit var hand: Button
        hand = Ui.button(this, handLabel()) { ctl.edit().putBoolean("left", !ctl.getBoolean("left", false)).apply(); hand.text = handLabel() }
        val ip = Ui.input(this, "IP do celular headset", store.getString("ip", "") ?: "")
        pad.put(hand); pad.put(ip)
        pad.put(Ui.button(this, "Menu do controle", primary = true) {
            val target = ip.text.toString().trim()
            val parts = target.split(".")
            if (parts.size != 4 || parts.any { (it.toIntOrNull() ?: -1) !in 0..255 }) ip.error = "Exemplo: 192.168.0.10"
            else {
                store.edit().putString("ip", target).apply()
                Prefs(this).host = "127.0.0.1"   // sem PC: o primeiro destino fica no próprio aparelho
                ctl.edit().putString("pc", "127.0.0.1, $target").remove("hmd").apply()
                RatoFiles.log(this, "menu do controle, headset $target")
                startActivity(Intent(this, ControllerActivity::class.java))
            }
        }, 16)
        pad.put(Ui.label(this, "No menu: Iniciar transmissão e depois Abrir controle."))

        fun show() {
            hmd.visibility = if (headset) View.VISIBLE else View.GONE
            pad.visibility = if (headset) View.GONE else View.VISIBLE
            if (headset) ControllerHub.start(this) else ControllerHub.stop()
        }
        lateinit var asHeadset: Button
        lateinit var asPad: Button
        fun choose(value: Boolean) {
            headset = value
            store.edit().putBoolean("headset", value).apply()
            asHeadset.text = if (value) "● Headset" else "Headset"
            asPad.text = if (value) "Controle" else "● Controle"
            show()
        }
        asHeadset = Ui.button(this, "Headset") { choose(true) }
        asPad = Ui.button(this, "Controle") { choose(false) }
        val roles = LinearLayout(this).apply {
            addView(asHeadset, LinearLayout.LayoutParams(0, -2, 1f))
            addView(asPad, LinearLayout.LayoutParams(0, -2, 1f))
        }

        val files = Ui.section(this, "📁", "Pasta RatoVR", "Registros e ajustes")
        folder = Ui.label(this, "")
        allow = Ui.button(this, "Permitir pasta na raiz do celular") { askStorage() }
        files.put(folder); files.put(allow)
        files.put(Ui.button(this, "Salvar relatório de erros") {
            val path = RatoFiles.saveReport(this)
            Toast.makeText(this, path?.let { "Salvo em $it" } ?: "Não foi possível salvar", Toast.LENGTH_LONG).show()
        })

        val page = Ui.page(this).apply {
            setPadding(Ui.dp(context, 16), Ui.dp(context, 36), Ui.dp(context, 16), Ui.dp(context, 32))
            put(Ui.title(context, "RatoVR", "Headset e controles sem PC"))
            put(roles, 16); put(hmd, 12); put(pad, 12); put(files, 12)
            put(Ui.button(context, "PC, apps e ajustes") { startActivity(Intent(context, MainActivity::class.java)) }, 16)
        }
        setContentView(ScrollView(this).apply { background = Ui.screenBg(); addView(page) })
        choose(headset)
    }

    private fun askStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 7)
    }

    private fun refreshFolder() {
        RatoFiles.prepare(this)
        folder.text = RatoFiles.root(this).absolutePath
        allow.visibility = if (RatoFiles.hasAccess(this)) View.GONE else View.VISIBLE
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) { refreshFolder() }

    override fun onResume() {
        super.onResume()
        if (headset) ControllerHub.start(this)
        refreshFolder()
        ui.removeCallbacks(tick); ui.post(tick)
    }

    override fun onPause() { ui.removeCallbacks(tick); super.onPause() }
    // a porta é liberada só quando outra tela assume; a Sala VR abre o receptor de novo
    override fun onStop() { if (isFinishing) ControllerHub.stop(); super.onStop() }
}
