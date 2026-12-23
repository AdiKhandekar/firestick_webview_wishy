package org.wishy.browser

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val mint = Color(0xFF55EBD5)
private val muted = Color(0xFFB8C9DC)
private val navy = Color(0xFF0A1426)

@Composable private fun Tile(modifier: Modifier, action: () -> Unit, body: @Composable RowScope.() -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.onFocusChanged { focus = it.isFocused }.clip(shape)
        .background(if (focus) Color(0xFF194255) else Color(0xFF16273E))
        .border(2.dp, if (focus) mint else Color.Transparent, shape)
        .clickable(onClick = action).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        content = body)
}

@Composable internal fun SiteLibrary(server: RemoteServer, dir: SiteDirectory, live: (Int) -> Boolean,
    open: (Int) -> Unit, invalidate: (Int) -> Unit, resume: (Watch) -> Unit, refresh: () -> Unit, back: () -> Unit) {
    var sites by remember { mutableStateOf(dir.sites()) }
    var startup by remember { mutableIntStateOf(dir.startup) }
    var panel by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedSite?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { Prefs(context) }
    var pointerSpeed by remember { mutableStateOf(prefs.pointerSpeed) }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var privateMode by remember { mutableStateOf(dir.privateMode) }
    var history by remember { mutableStateOf<List<Watch>>(emptyList()) }
    var chosen by remember { mutableStateOf<Watch?>(null) }
    var clear by remember { mutableStateOf(false) }
    LaunchedEffect(sites,privateMode,editing) {
        if (!privateMode) history = PlaybackHistory.recent(context).filter { w ->
            sites.any { it.id == w.slot && dir.remembers(it.id,it.url) && StreamySite.sameOrigin(it.url,w.page) }
        }
    }
    val add = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    DisposableEffect(editing,chosen,clear,panel) {
        server.busy = editing!=null || chosen!=null || clear || panel
        onDispose { server.busy=false }
    }
    BackHandler(onBack = back)
    MaterialTheme(colorScheme = darkColorScheme(primary = mint)) {
        Column(Modifier.fillMaxSize().background(navy).safeDrawingPadding().padding(36.dp,22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Streamy", Modifier.weight(1f), color=mint, fontWeight=FontWeight.Bold,fontSize=30.sp)
                Tile(Modifier, {
                    privateMode = !privateMode
                    dir.privateMode = privateMode
                    refresh()
                }) { Text(if(privateMode) "Private · On" else "Private · Off",color=if(privateMode) mint else Color.White) }
                val mode = if (startup == -2) "Last site" else sites.find { it.id == startup }?.name ?: "Library"
                Tile(Modifier.widthIn(max=280.dp), {
                    val options = listOf(-1,-2) + sites.map { it.id }
                    startup = options[(options.indexOf(startup)+1)%options.size]
                    dir.startup = startup
                }) { Text("Startup  ·  $mode", color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis) }
                Tile(Modifier.focusRequester(add), { editing=SavedSite(-1,"","",0) }) {
                    Text("+  Add site",color=mint,fontWeight=FontWeight.Bold)
                }
            }

            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if (!privateMode && history.isNotEmpty()) {
                    item {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Continue watching",Modifier.weight(1f),color=mint,fontSize=19.sp)
                            TextButton(onClick={clear=true}) { Text("Clear history") }
                        }
                    }
                    item { androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    items(history,key={it.key}) { w ->
                        Tile(Modifier.width(310.dp),
                            {chosen=w}) {
                            Column(Modifier.weight(1f)) {
                                Text(w.title,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(sites.find { it.id==w.slot }?.name.orEmpty()+"   ·   "+w.stamp(w.seconds)+" / "+w.stamp(w.duration),color=muted,fontSize=13.sp)
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(progress={w.seconds.toFloat()/w.duration},modifier=Modifier.fillMaxWidth(),color=mint)
                            }
                        }
                    }
                    } }
                }
                item { Text(if(sites.isEmpty()) "Add a website to get started" else "My websites   /   Most recent first",color=muted) }
                items(sites,key={it.id}) { site ->
                    val siteFocus = remember { FocusRequester() }
                    var isOpen by remember(site) { mutableStateOf(live(site.id)) }
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
                        Tile(Modifier.weight(1f).focusRequester(siteFocus).then(if (site == sites.firstOrNull()) Modifier.focusRequester(first) else Modifier),
                            { open(site.id) }) {
                            Box(Modifier.size(44.dp).background(if(site.id%2==0) mint else Color(0xFF95C8FF),
                                RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
                                Text(site.name.take(1).uppercase(),color=navy,fontWeight=FontWeight.Bold,fontSize=22.sp)
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(site.name,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=19.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(Uri.parse(site.url).host.orEmpty(),color=muted,fontSize=13.sp,maxLines=1)
                            }
                            if(isOpen) Text("Resume",color=mint)
                        }
                        if (isOpen) Tile(Modifier.height(60.dp), {
                            siteFocus.requestFocus()
                            invalidate(site.id)
                            isOpen = false
                        }) { Text("Close tab",color=Color.White) }
                        Tile(Modifier.height(60.dp),{editing=site}) { Text("Edit",color=Color.White) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Streamy v$version   ·   Hold Back for home",
                    Modifier.weight(1f), color=muted, fontSize=13.sp)
                Tile(Modifier, {
                    pointerSpeed = when (pointerSpeed) {
                        1f -> 1.5f
                        1.5f -> 2f
                        else -> 1f
                    }
                    prefs.pointerSpeed = pointerSpeed
                }) { Text("Cursor speed  ·  ${pointerSpeed}×", color=mint) }
                Spacer(Modifier.width(10.dp))
                Tile(Modifier,{panel=true}) { Text("Remote",color=mint) }
            }
        }
        LaunchedEffect(Unit) { if(sites.isEmpty()) add.requestFocus() else first.requestFocus() }
        if(panel) RemotePanel(server) { panel=false }
        if (clear) AlertDialog(onDismissRequest={clear=false},title={Text("Clear playback history for all sites?")},
            confirmButton={Button(onClick={PlaybackHistory.clear(context);history=emptyList();clear=false}){Text("Clear")}},
            dismissButton={TextButton(onClick={clear=false}){Text("Cancel")}})
        chosen?.let { w ->
            AlertDialog(onDismissRequest={chosen=null},title={Text(w.title,maxLines=2,overflow=TextOverflow.Ellipsis)},
                text={Text("Continue at "+w.stamp(w.seconds)+"? If needed, start the player within one minute.")},
                confirmButton={Button(onClick={chosen=null;resume(w)}){Text("Resume")}},
                dismissButton={Row {
                    TextButton(onClick={PlaybackHistory.remove(context,w);history=history-w;chosen=null}){Text("Remove")}
                    TextButton(onClick={PlaybackHistory.remove(context,w);chosen=null;resume(w.copy(seconds=0))}){Text("Start over")}
                }})
        }
        editing?.let { site ->
            SiteEditor(site, dir.remembers(site.id,site.url), { editing=null }, { name,url,enabled ->
                val id = if(site.id>=0) site.id else generateSequence(0){it+1}.first { !live(it) && dir.site(it)==null }
                if(site.url!=url || enabled!=dir.remembers(id,url)) invalidate(id)
                dir.save(id,name,url)
                dir.configure(id,enabled)
                sites=dir.sites()
                editing=null
            }, {
                invalidate(site.id)
                dir.remove(site.id)
                startup=dir.startup
                sites=dir.sites()
                editing=null
            })
        }
    }
}

// While navigating with the remote, neither row owns a text input connection.
@Composable private fun FieldRow(label: String, value: String, focus: FocusRequester, edit: () -> Unit) {
    Tile(Modifier.fillMaxWidth().focusRequester(focus), edit) {
        Column(Modifier.weight(1f)) {
            Text(label, color=muted, fontSize=13.sp)
            Text(value.ifBlank { "Select to enter" }, color=Color.White,
                maxLines=1, overflow=TextOverflow.Ellipsis)
        }
    }
}

private enum class SiteField { NAME, ADDRESS }

@Composable private fun SiteEditor(site:SavedSite, initial:Boolean, dismiss:()->Unit, save:(String,String,Boolean)->Unit, remove:()->Unit) {
    var name by remember { mutableStateOf(site.name) }
    var url by remember { mutableStateOf(site.url) }
    var manual by remember { mutableStateOf<Boolean?>(null) }
    val target=if("://" in url) url.trim() else "https://"+url.trim()
    val enabled=manual ?: if (site.url==target) initial else historyDefault(target)
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }
    val addressFocus = remember { FocusRequester() }
    var field by remember { mutableStateOf<SiteField?>(null) }
    var returnTo by remember { mutableStateOf(SiteField.NAME) }
    val selected = field
    if (selected != null) {
        val isName = selected == SiteField.NAME
        val input = remember { FocusRequester() }
        val original = if (isName) name else url
        var draft by remember(selected) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(
            original, selection=androidx.compose.ui.text.TextRange(original.length))) }
        val done = {
            if (isName) name = draft.text else {
                url = draft.text
                error = false
            }
            field = null
        }
        AlertDialog(onDismissRequest={field=null},
            title={Text(if (isName) "Display name (optional)" else "Website address")},
            text={
                OutlinedTextField(draft, { if (!isName || it.text.length <= 40) draft=it },
                    modifier=Modifier.fillMaxWidth().focusRequester(input), singleLine=true,
                    keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(
                        imeAction=androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={done()}))
                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) {
                    input.requestFocus()
                    keyboard?.show()
                }
            },
            confirmButton={Button(onClick=done){Text("Done")}},
            dismissButton={TextButton(onClick={field=null}){Text("Cancel")}})
        return
    }
    AlertDialog(onDismissRequest=dismiss,
        title={Text(if(deleting) "Remove this site?" else if(site.id<0) "Add website" else "Edit website")},
        text={
            if(deleting) Text("This closes the saved session and removes the shortcut for ${site.name}.")
            else Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                FieldRow("Display name (optional)", name, nameFocus) {
                    returnTo = SiteField.NAME
                    field = returnTo
                }
                FieldRow("Website address", url, addressFocus) {
                    returnTo = SiteField.ADDRESS
                    field = returnTo
                }
                LaunchedEffect(Unit) {
                    (if (returnTo == SiteField.NAME) nameFocus else addressFocus).requestFocus()
                }
                TextButton(onClick={manual=!enabled}) { Text(if(enabled) "Playback history · On" else "Playback history · Off") }
                if(initial && !enabled) Text("Saving clears this site's playback history.",color=muted)
                if(error) Text("Enter a valid web address",color=MaterialTheme.colorScheme.error)
                if(site.id>=0) TextButton(onClick={deleting=true}) { Text("Remove site") }
            }
        },
        confirmButton={Button(onClick={
            if(deleting) remove() else {
                if(StreamySite.canSave(target)) save(name,target,enabled) else error=true
            }
        }) {Text(if(deleting) "Remove" else "Save")}},
        dismissButton={TextButton(onClick=dismiss){Text("Cancel")}})
}
