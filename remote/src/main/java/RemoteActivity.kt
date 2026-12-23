package com.adikhandekar.streamy.remote

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.json.*
import java.util.concurrent.Executors

class RemoteActivity:ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("streamy",MODE_PRIVATE) }
    private val worker=Executors.newSingleThreadExecutor()
    private lateinit var status:TextView
    private lateinit var address:EditText
    private lateinit var sites:LinearLayout
    private lateinit var pairButton:Button
    private lateinit var backupLabel:TextView
    private val mint=Color.rgb(85,235,213)
    private val muted=Color.rgb(182,201,221)
    private val navy=Color.rgb(10,20,38)
    private val card=Color.rgb(23,41,65)
    private var pending=false
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun shape(tint:Int)=GradientDrawable().apply { setColor(tint); cornerRadius=dp(13).toFloat() }
    private fun LinearLayout.label(value:String,size:Int=15,tint:Int=muted)=TextView(this@RemoteActivity).also {
        it.text=value; it.textSize=size.toFloat(); it.setTextColor(tint)
        it.setPadding(0,dp(6),0,dp(6)); addView(it)
    }
    private fun LinearLayout.group(horizontal:Boolean=false,panel:Boolean=false)=LinearLayout(this@RemoteActivity).also {
        it.orientation=if(horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        addView(it,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(if(panel) 12 else 4) })
        if(panel) { it.background=shape(card); it.setPadding(dp(14),dp(10),dp(14),dp(14)) }
    }
    private fun LinearLayout.button(title:String,primary:Boolean=false,action:()->Unit)=Button(this@RemoteActivity).also {
        it.text=title; it.isAllCaps=false; it.textSize=14f
        it.background=shape(if(primary) mint else Color.rgb(38,65,92))
        it.setTextColor(if(primary) navy else Color.WHITE)
        it.setPadding(dp(4),dp(6),dp(4),dp(6))
        it.setOnClickListener { action() }
        addView(it,LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(dp(2),dp(3),dp(2),dp(3)) })
    }
    private fun LinearLayout.field(title:String,value:String="")=EditText(this@RemoteActivity).also {
        it.hint=title; it.setText(value); it.setSingleLine(true)
        it.setTextColor(Color.WHITE); it.setHintTextColor(muted)
        it.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        addView(it,LinearLayout.LayoutParams(-1,-2))
    }
    private fun note(s:String) { status.text=s; Toast.makeText(this,s,Toast.LENGTH_SHORT).show() }
    private fun confirm(title:String,message:String,yes:String,action:()->Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null)
            .setPositiveButton(yes){_,_->action()}.show()
    }
    private fun saved():Pairing?=runCatching {
        Pairing(prefs.getString("ip",null)!!,prefs.getString("pin",null)!!,prefs.getString("key",null)!!)
    }.getOrNull()
    private fun request(action:String, data:JSONObject=JSONObject(), target:Pairing?=saved(),
                        success:((JSONObject)->Unit)?=null) {
        if(target==null) { note("Pair your TV first"); return }
        if(pending) { note("Waiting for TV…"); return }
        pending=true
        worker.execute {
            val result=runCatching { target.send(data.put("action",action)) }
            runOnUiThread {
                pending=false
                if(isDestroyed || isFinishing) return@runOnUiThread
                val response=result.getOrNull()
                when {
                    response==null -> note("TV unavailable. Open Streamy on the same Wi-Fi. If its address changed, pair again.")
                    response.has("error") -> note(response.optString("error"))
                    else -> {
                        status.text="Connected  ·  "+target.ip
                        response.optJSONArray("sites")?.let { showSites(it) }
                        success?.invoke(response)
                    }
                }
            }
        }
    }
    private fun normalize(s:String)=s.trim().let { if(it.isEmpty() || "://" in it) it else "https://"+it }
    private fun open(url:String) {
        if(url.isBlank()) { note("Enter a website first"); return }
        request("open",JSONObject().put("url",normalize(url))) { note("Sent to TV") }
    }
    private fun edit(site:JSONObject?) {
        val panel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(dp(20),0,dp(20),0) }
        val name=panel.field("Display name (optional)",site?.optString("name").orEmpty())
        name.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        val link=panel.field("Website address",site?.optString("url") ?: address.text.toString())
        if(site!=null) panel.label("Changing the address clears this site's viewing progress.")
        val dialog=AlertDialog.Builder(this).setTitle(if(site==null) "Add website" else "Edit website")
            .setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Save",null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val url=normalize(link.text.toString())
            if(url.isBlank()) { link.error="Enter an address"; return@setOnClickListener }
            val data=JSONObject().put("url",url).put("name",name.text.toString())
            if(site!=null) data.put("id",site.getInt("id")).put("original",site.getString("url"))
            request(if(site==null) "add" else "edit",data) { dialog.dismiss();note("Saved on TV") }
        }
    }
    private fun showSites(list:JSONArray) {
        sites.removeAllViews()
        if(list.length()==0) sites.label("No saved websites yet.")
        for(i in 0 until list.length()) {
            val item=list.getJSONObject(i)
            val title=item.getString("name")
            val url=item.getString("url")
            with(sites.group(panel=true)) {
                label(title,19,Color.WHITE)
                label(url,13).maxLines=2
                with(group(true)) {
                    button("Open",true) { open(url) }
                    button("Edit") { edit(item) }
                    button("Remove") {
                        confirm("Remove $title?","This also removes its saved progress on the TV.","Remove") {
                            request("remove",JSONObject().put("id",item.getInt("id")).put("original",url))
                        }
                    }
                }
            }
        }
    }
    private fun backupInfo() {
        val raw=prefs.getString("backup",null)
        backupLabel.text=if(raw==null) "No backup on this phone" else
            "On this phone  ·  "+JSONArray(raw).length()+" sites  ·  "+prefs.getString("date","")
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val scroll=ScrollView(this)
        scroll.setBackgroundColor(navy)
        scroll.setOnApplyWindowInsetsListener { v,insets ->
            v.setPadding(0,insets.systemWindowInsetTop,0,insets.systemWindowInsetBottom);insets
        }
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),dp(16),dp(18),dp(28))
            isFocusableInTouchMode=true
        }
        scroll.addView(root)
        with(root) {
            label("Streamy Remote 1.1",29,mint)
            status=label("On the TV, choose Remote → Pair phone.")
            with(group(true)) {
                pairButton=button(if(saved()==null) "Scan TV code" else "Pair again") {
                    if(checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)
                        scan()
                    else permission.launch(android.Manifest.permission.CAMERA)
                }
                button("Use photo") { photo.launch(arrayOf("image/*")) }
                button("Refresh") { request("list") }
            }
            with(group(panel=true)) {
                label("Send a link",19,Color.WHITE)
                address=field("Website or shared link",state?.getString("link").orEmpty())
                with(group(true)) {
                    button("Open on TV",true) { open(address.text.toString()) }
                    button("Add website") { edit(null) }
                }
            }
            with(group(true)) {
                button("−10 s"){request("rewind")}
                button("Play / pause"){request("toggle")}
                button("+10 s"){request("forward")}
                button("TV home"){request("home")}
            }
            with(group(panel=true)) {
                label("Website backup",18,Color.WHITE)
                backupLabel=label("",13)
                backupInfo()
                with(group(true)) {
                    button("Back up") {
                        confirm("Save websites on this phone?","Replaces the previous local backup. Includes addresses, names and history settings only.","Back up") {
                            request("list") { result ->
                                val data=result.getJSONArray("sites")
                                if(data.length() !in 1..200) note("Backups support 1–200 websites")
                                else {
                                    prefs.edit().putString("backup",data.toString()).putString("date",
                                        java.text.DateFormat.getDateInstance().format(java.util.Date())).apply()
                                    backupInfo();note("Backup saved")
                                }
                            }
                        }
                    }
                    button("Restore") {
                        val raw=prefs.getString("backup",null)
                        if(raw==null) note("No backup yet")
                        else confirm("Restore to this TV?","Adds missing URLs and keeps existing sites.","Restore") {
                            request("restore",JSONObject().put("sites",JSONArray(raw))) { note("Restore complete") }
                        }
                    }
                }
            }
            label("My websites",21,Color.WHITE)
            sites=group()
        }
        setContentView(scroll)
        root.requestFocus()
        if(state==null) shared(intent)
        if(saved()!=null) request("list")
    }
    override fun onSaveInstanceState(out:Bundle) {
        out.putString("link",address.text.toString())
        super.onSaveInstanceState(out)
    }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent);setIntent(intent);shared(intent) }
    private fun shared(intent:Intent) {
        if(intent.action!=Intent.ACTION_SEND) return
        val value=intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        address.setText(Regex("""https?://\S+""").find(value)?.value ?: value)
        address.requestFocus()
    }
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if(allowed) scan() else note("Camera permission denied. Try Use photo.")
    }
    private val photo=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) worker.execute {
            val code=runCatching { readPhoto(contentResolver,uri) }.getOrNull()
            runOnUiThread {
                if(!isDestroyed && !isFinishing) {
                    if(code==null) note("No TV code found. Try a closer, clearer picture.") else pair(code)
                }
            }
        }
    }
    private var scanner:AlertDialog?=null
    private fun scan() {
        if(scanner?.isShowing==true) return
        runCatching { scanner=scanDialog(this,::pair) }.onFailure { note("Camera unavailable. Try Use photo.") }
    }
    private fun pair(raw:String) {
        val tv=runCatching {
            val parts=raw.split('|')
            require(parts.size==4 && parts[0]=="streamy5")
            Pairing(parts[1],parts[2],parts[3])
        }.getOrNull()
        if(tv==null) { note("Scan a Streamy TV pairing code"); return }
        request("pair",target=tv) { reply ->
            prefs.edit().putString("ip",tv.ip).putString("pin",tv.pin).putString("key",reply.getString("key")).apply()
            pairButton.text="Pair again"
            note("Paired. Select Done on the TV.")
            request("list")
        }
    }
    override fun onDestroy() { scanner?.dismiss();worker.shutdownNow();super.onDestroy() }
}
