function setDownload(title,state,elapsedTime,downloadSpeed,remainingTime,downloadSize,fileSize,path,url,id,progress,percent) {
    const template = document.getElementById("template-download-card");
    let download = template.cloneNode(true);
    if(document.getElementById(id)) {
        download = document.getElementById(id);
    } else {
        download.id = id;
        if(state) {
            if(state==="RUNNING") {
                const doc = document.getElementById("waiting-downloads");
                doc.parentNode.insertBefore(download,doc);
            } else if(state==="WAITING") {
                const doc = document.getElementById("failed-downloads");
                doc.parentNode.insertBefore(download,doc);
            } else if(state==="FAILED") {
                const doc = document.getElementById("finished-downloads");
                doc.parentNode.insertBefore(download,doc);
            } else {
                template.parentNode.insertBefore(download,template);
            }
        } else {
            template.parentNode.insertBefore(download,template);
        }
    }
    download.querySelector(".download-id").innerText = id;

    if(title) {
        download.querySelector(".download-title").innerText = title;
    }

    if(state) {
        download.querySelector(".download-state").innerText = state;
    }

    if(elapsedTime) {
        download.querySelector(".download-elapsed-time").innerText = elapsedTime;
    }

    if(remainingTime) {
        download.querySelector(".download-estimated-time").innerText = remainingTime;
    }

    if(downloadSize) {
        download.querySelector(".download-size").innerText = downloadSize;
    }

    if(fileSize) {
        download.querySelector(".download-file-size").innerText = fileSize;
    }

    if(path) {
        download.querySelector(".download-path").innerText = path;
    }

    if(url) {
        download.querySelector(".download-url").innerText = url;
    }

    if(progress) {
        download.querySelector(".download-progress").innerText = progress;
    }

    if(Number.isFinite(percent)) {
        download.querySelector(".progress-bar").style.width = percent+"%";
    }

    if(downloadSpeed) {
        download.querySelector(".download-speed").innerText = downloadSpeed;
    }
}

const downloadLabels = {
    WAITING:["Wartet","Queued"], PREPARING:["Vorbereitung","Preparing"], RUNNING:["Läuft","Running"], PAUSED:["Pausiert","Paused"],
    FINISHED:["Fertig","Finished"], FAILED:["Fehlgeschlagen","Failed"], NEEDS_FILE:["Datei erforderlich","File required"], CANCELLED:["Abgebrochen","Cancelled"]
};
const formatBytes = n => !Number.isFinite(n) || n < 0 ? "—" : (n / 1048576).toLocaleString(document.documentElement.lang,{maximumFractionDigits:1})+" MiB";

async function refreshDownloads() {
    const status = document.getElementById("download-status");
    try {
        const {packs,files} = await desktopRequest("downloads.list");
        status.textContent = files.length || packs.length ? "" : languageText("Keine Downloads","No downloads");
        for (const item of [...packs,...files]) {
            const pack = Object.hasOwn(item,"done");
            const percent = item.state === "FINISHED" ? 100 : pack ? (item.total ? item.done*100/item.total : 0) : Math.max(0,item.percent || 0);
            const seconds = pack ? Math.max(0,(item.ended || Date.now()/1000)-item.started) : item.seconds;
            const size = pack ? (item.total ? item.done+" / "+item.total+" "+languageText("Dateien","files") : "—") : formatBytes(item.size);
            const currentSpeed = pack ? (seconds ? item.bytes/1048576/seconds : 0) : item.speed;
            const remain = !pack && currentSpeed>0 && item.size>item.bytes ? Math.round((item.size-item.bytes)/1048576/currentSpeed)+" s" : "—";
            setDownload(item.name,item.state, Math.floor(seconds)+" s",item.state === "RUNNING" ? currentSpeed.toFixed(1)+" MiB/s" : "—",remain,
                formatBytes(item.bytes),size,item.path || "—",item.url || "—",item.id,Math.floor(percent)+"%",percent);
            const card = document.getElementById(item.id);
            card.querySelector(".download-state").textContent=languageText(...downloadLabels[item.state]);
            let controls = card.querySelector(".desktop-actions");
            if (!controls) { controls=uiElement("div",null,"desktop-actions"); card.append(controls); }
            const contentKey=item.state+"|"+(item.filePage||"");
            if (controls.dataset.state === contentKey) continue;
            controls.dataset.state=contentKey; controls.replaceChildren();
            const control = (key,label) => controls.append(uiButton(label,async event => {
                event.currentTarget.disabled=true;
                try { await desktopRequest("downloads.control",{id:item.id,control:key}); }
                catch(e) { status.textContent=e.message; }
            }));
            if (item.state === "RUNNING") control("pause",languageText("Pausieren","Pause"));
            if (item.state === "PAUSED") control("resume",languageText("Fortsetzen","Resume"));
            if (["RUNNING","PAUSED","WAITING","PREPARING","NEEDS_FILE"].includes(item.state)) control("cancel",languageText("Abbrechen","Cancel"));
            if (item.state === "NEEDS_FILE") {
                controls.append(uiElement("p",languageText("Diese Datei auf CurseForge herunterladen und auswählen: ","Download this file from CurseForge and select it: ")+item.detail));
                const error=uiElement("p");
                controls.append(uiButton(languageText("Dateiseite öffnen","Open file page"),() => desktopRequest("app.openUrl",{url:item.filePage}).catch(e => error.textContent=e.message)),
                    uiButton(languageText("Datei auswählen","Choose file"),async event => {
                        const button=event.currentTarget; button.disabled=true;
                        try { await desktopRequest("downloads.file",{id:item.id}); error.textContent=""; }
                        catch(e) { error.textContent=e.message; }
                        finally {button.disabled=false;}
                    }),error);
            } else if (item.detail) controls.append(uiElement("p",item.detail));
            if (pack && ["CANCELLED","FAILED"].includes(item.state))
                controls.append(uiButton(languageText("Erneut installieren","Retry installation"),event => {
                    event.currentTarget.disabled=true;
                    desktopRequest("downloads.retry",{id:item.id}).catch(e => status.textContent=e.message);
                }));
            if (pack && item.state === "FINISHED") {
                const link = uiElement("a",languageText("In der Library öffnen","Open in library"));
                link.href="library.html?moduleId=minecraft&viewId="+encodeURIComponent(item.path); controls.append(link);
            }
        }
    } catch (e) { status.textContent=e.message; }
    setTimeout(refreshDownloads,1200);
}
addEventListener("DOMContentLoaded",refreshDownloads);
