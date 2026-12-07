const catalogSources = {nex: "Zyndex / NEX", modrinth: "Modrinth", curseforge: "CurseForge"};
const catalogViews = new Map();
let catalogEpoch = 0, catalogTimer;
let catalogReady = false, catalogStarted = false;

async function startCatalog() {
    if (catalogStarted) return;
    catalogStarted = true;
    const filters = document.getElementById("catalog-filters");
    filters.append(uiElement("h3",languageText("Quellen","Sources")));
    const status = document.getElementById("catalog-status");
    status.textContent = languageText("Quellen werden geladen …","Loading sources…");
    let enabled;
    try { enabled = await desktopRequest("catalog.sources"); }
    catch (e) {
        status.replaceChildren(e.message + " ",uiButton(languageText("Erneut versuchen","Retry"),() => { filters.replaceChildren(); catalogStarted=false; startCatalog(); }));
        return;
    }
    for (const [source,name] of Object.entries(catalogSources)) {
        const section = uiElement("section");
        const label = uiElement("label",null,"source-toggle");
        const toggle = uiElement("input"); toggle.type = "checkbox"; toggle.checked = enabled[source];
        label.append(toggle,name); section.append(label); filters.append(section);
        const view = {source, toggle, fields: {}, next: 0, pending:false, error:"", nodes:[]};
        catalogViews.set(source,view);
        if (source !== "nex") {
            const details = uiElement("details");
            details.append(uiElement("summary",languageText("Filter","Filters"))); section.append(details);
            for (const [field,title] of [["category",languageText("Kategorie","Category")],["game",languageText("Minecraft-Version","Minecraft version")],["loader","Modloader"],["sort",languageText("Sortierung","Sort by")]]) {
                const label = uiElement("label",title), select = uiElement("select");
                select.add(new Option(field === "sort" ? languageText("Relevanz","Relevance") : languageText("Alle","All"),""));
                view.fields[field] = select; label.append(select); details.append(label);
                select.onchange = () => {
                    if (source === "curseforge" && field === "game") {
                        view.fields.loader.disabled = !select.value;
                        if (!select.value) view.fields.loader.value = "";
                    }
                    scheduleCatalog(0);
                };
                if (field === "sort") {
                    select.add(new Option("Downloads","downloads"));
                    select.add(new Option(languageText("Zuletzt aktualisiert","Recently updated"),"updated"));
                } else {
                    if (source === "curseforge" && field === "loader") {
                        select.disabled = true;
                        select.title = languageText("Zuerst Minecraft-Version wählen","Select a Minecraft version first");
                    }
                    async function load() {
                        try {
                            const options = await desktopRequest("catalog.filters",{source,field});
                            for (const option of options) select.add(new Option(option.label,option.value));
                        } catch (e) {
                            const retry = uiButton(languageText("Filter erneut laden","Retry filter"),() => { retry.remove(); load(); });
                            retry.title = e.message; label.append(retry);
                        }
                    }
                    details.addEventListener("toggle",function first() {
                        if (details.open) { details.removeEventListener("toggle",first); load(); }
                    });
                }
            }
            details.hidden = !toggle.checked;
        }
        toggle.onchange = () => {
            const details = section.querySelector("details");
            if (details) details.hidden = !toggle.checked;
            const enabled = toggle.checked;
            view.saving = (view.saving || Promise.resolve()).then(() => desktopRequest("catalog.source",{source,enabled})).catch(e => status.textContent=e.message);
            scheduleCatalog(0);
        };
    }
    catalogReady = true; scheduleCatalog(0);
}

function scheduleCatalog(delay = 250) {
    if (!catalogReady) return;
    const epoch = ++catalogEpoch;
    clearTimeout(catalogTimer);
    for (const view of catalogViews.values()) {
        view.nodes.forEach(node => node.remove());
        Object.assign(view,{next:0, pending:false, error:"", nodes:[]});
    }
    document.getElementById("load-more").hidden = true;
    catalogTimer = setTimeout(() => { if (epoch === catalogEpoch) loadCatalogPage(); },delay);
}

function catalogParams(view) {
    return Object.fromEntries(Object.entries(view.fields).map(([field,input]) => [field,input.value]));
}

function loadCatalogPage() {
    for (const view of catalogViews.values()) {
        if (view.toggle.checked && !view.pending && view.next != null) fetchCatalog(view,catalogEpoch);
    }
    renderCatalogStatus();
}

async function fetchCatalog(view,epoch) {
    view.pending = true; view.error = ""; renderCatalogStatus();
    try {
        const page = await desktopRequest("catalog.search",{source:view.source,query:document.getElementById("search-bar").value.trim(),offset:view.next,...catalogParams(view)});
        if (epoch !== catalogEpoch) return;
        const seen = new Set(view.nodes.map(node => node.dataset.project));
        for (const hit of page.hits) if (!seen.has(hit.id)) {
            seen.add(hit.id);
            view.nodes.push(catalogCard(view,hit));
        }
        view.next = page.next ?? null;
        const anchor = document.getElementById("result-template");
        const fragment = document.createDocumentFragment();
        const length = Math.max(0,...Array.from(catalogViews.values(),v => v.nodes.length));
        for (let i=0; i<length; i++) for (const v of catalogViews.values()) if (v.nodes[i]) fragment.append(v.nodes[i]);
        anchor.before(fragment);
    } catch (e) { if (epoch === catalogEpoch) view.error = e.message; }
    finally { if (epoch === catalogEpoch) { view.pending=false; renderCatalogStatus(); } }
}

function renderCatalogStatus() {
    const status = document.getElementById("catalog-status");
    status.replaceChildren();
    const enabled = Array.from(catalogViews.values()).filter(v => v.toggle.checked);
    const busy = enabled.filter(v => v.pending);
    if (busy.length) status.append(languageText("Suche läuft · ","Searching · ") + busy.map(v => catalogSources[v.source]).join(", "));
    for (const view of enabled.filter(v => v.error)) {
        const row = uiElement("div",catalogSources[view.source]+" · "+view.error+" ");
        row.append(uiButton(languageText("Erneut versuchen","Retry"),() => fetchCatalog(view,catalogEpoch))); status.append(row);
    }
    if (!enabled.length) status.textContent = languageText("Wähle mindestens eine Quelle.","Select at least one source.");
    else if (!busy.length && enabled.every(v => !v.nodes.length && !v.error)) status.textContent = languageText("Keine Modpacks gefunden.","No modpacks found.");
    document.getElementById("load-more").hidden = busy.length > 0 || !enabled.some(v => v.next != null && !v.error);
}

function catalogCard(view,hit) {
    const card = document.getElementById("result-template").cloneNode(true);
    card.removeAttribute("id"); card.dataset.project = hit.id;
    card.querySelector(".result-title").textContent = hit.name;
    card.querySelector(".result-authors").textContent = hit.author || "—";
    card.querySelector(".result-description").textContent = hit.summary || "";
    card.querySelector(".result-meta").textContent = [catalogSources[view.source],hit.downloads ? Number(hit.downloads).toLocaleString(document.documentElement.lang)+" Downloads" : "",
        hit.followers ? Number(hit.followers).toLocaleString(document.documentElement.lang)+languageText(" Follower"," followers") : ""].filter(Boolean).join(" · ");
    const img = card.querySelector("img"); img.loading = "lazy"; img.alt = "";
    if (/^https:\/\//i.test(hit.image || "")) img.src = hit.image;
    const actions = card.querySelector(".result-actions"); actions.replaceChildren();
    const install = uiButton(languageText("Installieren","Install"),() => choosePack(view,hit),"bx-download");
    install.classList.add("catalog-action","primary"); actions.append(install);
    if (/^https:\/\//i.test(hit.url || "")) {
        const link = uiButton(languageText("Projektseite","Project page"),() => desktopRequest("app.openUrl",{url:hit.url}).catch(e => document.getElementById("catalog-status").textContent=e.message),"bx-link-external");
        link.classList.add("catalog-action"); actions.append(link);
    }
    return card;
}

async function choosePack(view,hit) {
    const {dialog,body,status} = desktopDialog(hit.name);
    status.textContent = languageText("Versionen werden geladen …","Loading versions…");
    try {
        const label = uiElement("label",languageText("Modpack-Version","Modpack version"));
        const select = uiElement("select"); label.append(select);
        const more = uiButton(languageText("Weitere Versionen","More versions"),() => loadReleases());
        let next = 0;
        async function loadReleases() {
            more.disabled = true;
            try {
                const page = await desktopRequest("catalog.releases",{source:view.source,project:hit.id,offset:next,...catalogParams(view)});
                for (const release of page.releases) select.add(new Option([release.name,release.game].filter(Boolean).join(" · "),release.id));
                next = page.next ?? null;
                more.hidden = next == null;
                status.textContent = select.length ? "" : languageText("Keine passende Version verfügbar.","No matching version available.");
                start.disabled = !select.length;
            } catch (e) {
                status.textContent = e.message;
                more.hidden = false;
                more.textContent = languageText("Versionen erneut laden","Retry versions");
            } finally { more.disabled = false; }
        }
        const start = uiButton(languageText("Instanz installieren","Install instance"),async () => {
            start.disabled = true;
            try {
                const job = await desktopRequest("catalog.install",{source:view.source,project:hit.id,version:select.value,name:hit.name});
                body.replaceChildren();
                status.textContent = languageText("Installation läuft.","Installation in progress.");
                const link = uiElement("a",languageText("Downloads öffnen","Open downloads")); link.href = "downloads.html"; body.append(link);
                while (dialog.open) {
                    const snapshot = await desktopRequest("downloads.list");
                    const current = snapshot.packs.find(p => p.id === job.id);
                    if (current?.state === "FINISHED") {
                        status.textContent = languageText("Instanz installiert.","Instance installed.");
                        link.textContent=languageText("In der Library öffnen","Open in library");
                        link.href="library.html?moduleId=minecraft&viewId="+encodeURIComponent(current.path); break;
                    }
                    if (["CANCELLED","FAILED"].includes(current?.state)) throw new Error(current.detail || languageText("Abgebrochen","Cancelled"));
                    if (current?.state === "NEEDS_FILE") status.textContent=languageText("Datei in Downloads auswählen: ","Select the file in Downloads: ")+current.detail;
                    else if (current?.total) status.textContent = languageText("Installiere Dateien","Installing files")+" · "+current.done+" / "+current.total;
                    await new Promise(resolve => setTimeout(resolve,1000));
                }
            } catch (e) { status.textContent=e.message; if (dialog.open) { body.replaceChildren(label,more,start); start.disabled=false; } }
        },"bx-download");
        start.disabled=true; start.classList.add("primary"); body.append(label,more,start); await loadReleases();
    } catch (e) { status.textContent=e.message; }
}
