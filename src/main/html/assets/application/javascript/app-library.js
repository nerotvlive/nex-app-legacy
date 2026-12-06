let lastHighlighted = "";
let highlighted = "";
let moduleId = "shared";

function initLibrary(skipConnector) {
    const urlParams = new URLSearchParams(window.location.search);
    moduleId = urlParams.get("moduleId") ?? localStorage.getItem("settings.lastLibraryModule") ?? "minecraft";
    if (moduleId === "minecraft") {
        document.getElementById("select-game-module").value = moduleId;
        setTitle(null, "Minecraft");
        minecraftRequest("library");
        return;
    }
    if (moduleId !== "-1") {
        if (!skipConnector) connector("sync.library.module." + moduleId);
        if (optionExists("select-game-module", moduleId)) document.getElementById("select-game-module").value = moduleId;
        if (urlParams.has("viewId")) showView(urlParams.get("viewId"));
    }
    console.log("[CONNECTOR] init.library");
}

function optionExists(selectId, value) {
    const selectElement = document.getElementById(selectId);
    const options = selectElement.options;
    for (let i = 0; i < options.length; i++) {
        if (options[i].value === value) {
            return true;
        }
    }
    return false;
}

function addModuleToList(title,moduleId,image) {
    const template = document.getElementById('add-module-option');
    const entry = template.cloneNode(true);
    entry.value = moduleId;
    entry.innerText = title;
    template.parentNode.insertBefore(entry,template);
}

function onModuleChange() {
    const module = document.getElementById('select-game-module').value;
    if(module) {
        if(module!=="-1") {
            localStorage.setItem("settings.lastLibraryModule",module);
            location.href = "library.html?moduleId="+module;
        } else {
            location.href = "library.html?moduleId=-1";
        }
    }
}

function highlight(id) {
    const highlight = document.getElementById(id);
    if(highlight) {
        const oldHighlight = document.getElementById(highlighted);
        if(oldHighlight) {
            if(oldHighlight.classList.contains("active")) {
                oldHighlight.classList.remove("active");
            }
        }
        if(!highlight.classList.contains("active")) {
            highlight.classList.add("active");
        }
        lastHighlighted = highlight;
        highlighted = id;
    }
}

function addAction(title,iconClass,onclick,id) {
    if(document.getElementById(id)) {
        return;
    }
    const actionTemplate = document.getElementById("group-actions-entry");
    const actionEntry = actionTemplate.cloneNode(true);
    actionEntry.querySelector("img").style.display = "none";
    actionEntry.querySelector("p").innerText = title;
    actionEntry.querySelector("i").classList = iconClass;
    actionEntry.id = id;
    if(onclick) {
        actionEntry.onclick = function () {
            eval(onclick);
        }
    }
    actionTemplate.parentNode.insertBefore(actionEntry,actionTemplate);
}

function addGroup(title,id) {
    if(document.getElementById(id)) {
        return;
    }
    const actionTemplate = document.getElementById("menu-group-template");
    const actionEntry = actionTemplate.cloneNode(true);
    actionEntry.querySelector("h3").innerText = title;
    actionEntry.querySelector("li").id = "template-"+id+"-entry";
    actionEntry.querySelector("li").style.display = "none";
    actionEntry.id = id;
    actionTemplate.parentNode.insertBefore(actionEntry,actionTemplate);
}

function addGroupEntry(groupId,title,id,image,select,launch) {
    if(document.getElementById(id)) {
        return;
    }
    const actionTemplate = document.getElementById("template-"+groupId+"-entry");
    const actionEntry = actionTemplate.cloneNode(true);

    actionEntry.id = id;
    actionEntry.style.display = "inherit";
    actionEntry.onclick = select || function () {
        connector("sync.button.library.menu.group."+groupId+"."+id);
    };
    if (launch) {
        actionEntry.addEventListener("dblclick", launch);
    } else {
        actionEntry.addEventListener("dblclick", () => {
            connector("async.java.button.launch." + id);
            actionEntry.querySelector("p").innerText = "Starting...";
            setTimeout(() => actionEntry.querySelector("p").innerText = title, 5000);
        });
    }
    if (select) {
        actionEntry.tabIndex = 0;
        actionEntry.setAttribute("role", "button");
        actionEntry.onkeydown = event => {
            if (event.key === "Enter" || event.key === " ") {
                event.preventDefault();
                select();
            }
        };
    }

    if(title) {
        actionEntry.querySelector("p").innerText = title;
    }

    const n = Math.floor(Math.random() * 6) + 1;
    let i = "";
    if(Math.random() < 0.5) {
        i="bx bx-dice-"+n;
    } else {
        i="bx bxs-dice-"+n;
    }
    if(image) {
        if(image!=="") {
            actionEntry.querySelector("i").style.display = "none";
            actionEntry.querySelector("img").src = image;
        } else {
            actionEntry.querySelector("img").style.display = "none";
            actionEntry.querySelector("i").classList = i;
        }
    } else {
        actionEntry.querySelector("img").style.display = "none";
        actionEntry.querySelector("i").classList = i;
    }

    actionTemplate.parentNode.insertBefore(actionEntry,actionTemplate);

    if(id === highlighted) {
        highlighted = "";
        highlight(id);
    }
}

function setTitle(img,text,options_) {
    const title = document.getElementById("title-name");
    const image = document.getElementById("title-image");
    const options = document.getElementById("title-options");
    if(text) {
        title.innerText = text;
    } else {
        title.innerText = ""
    }
    if(img) {
        image.style.display = "inherit";
        image.src = img;
    } else {
        image.style.display = "none";
        image.src = "";
    }
    if(options_) {
        options.style.display = "inherit";
        options.innerHTML = options_;
    } else {
        options.style.display = "none";
        options.innerHTML = "";
    }
    document.getElementById("library-overlay").classList.remove("active");
}

function toggleOverlay(button) {
    const overlay = document.getElementById("library-overlay");
    if(overlay.classList.contains("active")) {
        overlay.classList.remove("active");
        if(button) {
            document.getElementById(button).classList.remove("active");
        }
    } else {
        overlay.classList.add("active");
        if(button) {
            document.getElementById(button).classList.add("active");
        }
    }
}

function setOverlayContent(content) {
    document.getElementById("library-overlay").innerHTML = content;
}

function addOverlayContent(content) {
    document.getElementById("library-overlay").innerHTML += content;
}

function clearOverlay() {
    document.getElementById("library-overlay").innerHTML = "";
}

function setViewDescription(description) {
    const desc = document.getElementById("view-description");
    if(description) {
        desc.innerHTML = description;
    } else {
        desc.innerHTML = "<i class='bx bx-loader-alt bx-spin'></i> Loading...";
    }
}

function setViewImage(image_) {
    const image = document.getElementById("view-image");
    const container = document.getElementById("view-image-container");
    if(image_) {
        container.style.display = "inherit";
        image.src = image_;
    } else {
        container.style.display = "none";
        image.src = "";
    }
}

function showView(id) {
    document.getElementById("library-view").style.display = "inherit";
    document.querySelector(".cnt").style.backgroundImage = "url('')";
    setTitle(); setViewImage(); setViewDescription(); disableLaunch();
    connector("sync.library.module." + moduleId + ".view." + id);
    highlight(id);
}

function disableLaunch() {
    const button = document.getElementById("view-launch");
    setLaunch("LAUNCH","bx bx-x-circle");
}

let launchRequest = "";
function launch_() {
    if(launchRequest) {
        const button = document.getElementById("view-launch");
        if(button.classList.contains("active")) {
            connector(launchRequest);
        }
    }
}

function setLaunch(title,icon,className,connectorRequest) {
    const button = document.getElementById("view-launch");

    let launch = "LAUNCH";
    if(title) {
        launch = title;
    }
    button.querySelector("span").innerText = title;

    let i = "bx bx-rocket";
    if(icon) {
        i = icon;
    }
    button.querySelector("i").className = icon;

    let cN = "hover-wiggle";
    if(className) {
        cN = "hover-wiggle "+className;
    }
    button.className = cN;

    if(connectorRequest) {
        button.onclick = function () {
            launchRequest = connectorRequest;
            launch_();
            launchRequest = "";
        }
    } else {
        launchRequest = "";
        button.onclick = null;
    }
}

function enableLaunch() {
    const button = document.getElementById("view-launch");
    if(!button.classList.contains("active")) {
        button.classList.add("active");
    }
}

addEventListener("DOMContentLoaded", () => {
    disableLaunch(); initLibrary();
});
const minecraftText = document.documentElement.lang === "de" ? {
    instances: "Installierte Instanzen", ready: "Starten", starting: "Startet …", running: "Läuft",
    failed: "Start fehlgeschlagen · Erneut versuchen", missing: "Instanz nicht gefunden",
    login: "Mit Microsoft anmelden", signingIn: "Anmeldung läuft …",
    loginFailed: "Anmeldung fehlgeschlagen · Erneut versuchen", error: "Bibliothek konnte nicht geladen werden."
} : {
    instances: "Installed instances", ready: "Launch", starting: "Starting…", running: "Running",
    failed: "Launch failed · Retry", missing: "Instance not found",
    login: "Sign in with Microsoft", signingIn: "Signing in…",
    loginFailed: "Sign-in failed · Retry", error: "Could not load the library."
};
let minecraftEntries = new Map();
let selectedMinecraft;
let signedIn = false;
let loginState = "login";

function renderMinecraftLibrary(entries, authenticated) {
    signedIn = authenticated;
    minecraftEntries = new Map(entries.map(entry => [entry.path, entry]));
    document.getElementById("minecraft-instances")?.remove();
    addGroup(minecraftText.instances, "minecraft-instances");
    for (const entry of entries) {
        const select = () => selectMinecraft(entry);
        addGroupEntry("minecraft-instances", entry.name, "mc-" + entry.path, entry.icon, select, () => {
            select();
            launchMinecraft();
        });
    }
    document.getElementById("minecraft-empty").hidden = entries.length !== 0;
    document.getElementById("library-view").style.display = entries.length ? "inherit" : "none";
    const requested = new URLSearchParams(location.search).get("viewId");
    const previous = minecraftEntries.get(requested || selectedMinecraft?.path || localStorage.getItem("minecraft.lastInstance"));
    selectedMinecraft = null;
    if (entries.length) selectMinecraft(previous || entries[0]);
}

function selectMinecraft(entry) {
    selectedMinecraft = entry;
    localStorage.setItem("minecraft.lastInstance", entry.path);
    highlight("mc-" + entry.path);
    setTitle(entry.icon, entry.name);
    setViewImage(entry.thumbnail);
    const detail = ["Minecraft " + entry.version, entry.loader, entry.summary].filter(Boolean);
    document.getElementById("view-description").textContent = detail.join(" · ");
    updateMinecraftButton();
}

function updateMinecraftButton() {
    if (!selectedMinecraft) return;
    let state = selectedMinecraft.state;
    if (!signedIn && (state === "ready" || state === "failed")) state = loginState;
    const enabled = ["ready", "failed", "login", "loginFailed"].includes(state);
    const icon = {ready: "bx-rocket", running: "bx-check", login: "bx-log-in",
        starting: "bx-loader-alt bx-spin", signingIn: "bx-loader-alt bx-spin"};
    setLaunch(minecraftText[state], "bx " + (icon[state] || "bx-error"), enabled ? "active" : "");
    const button = document.getElementById("view-launch");
    button.disabled = !enabled;
    button.onclick = enabled ? launchMinecraft : null;
}

function launchMinecraft() {
    const entry = selectedMinecraft;
    if (!entry || !["ready", "failed"].includes(entry.state)) return;
    if (!signedIn) {
        if (loginState === "signingIn") return;
        loginState = "signingIn";
        updateMinecraftButton();
        minecraftRequest("login");
        return;
    }
    minecraftLaunchState(entry.path, "starting");
    minecraftRequest("start", entry.path);
}

function minecraftLoginFinished(success) {
    signedIn = success;
    loginState = success ? "login" : "loginFailed";
    updateMinecraftButton();
}

function minecraftLaunchState(path, state) {
    const entry = minecraftEntries.get(path);
    if (!entry) return;
    if (state === "login") {
        signedIn = false;
        loginState = "login";
        state = "ready";
    }
    entry.state = state;
    if (selectedMinecraft === entry) updateMinecraftButton();
}

function minecraftRequestFailed() {
    document.getElementById("minecraft-error").textContent = minecraftText.error;
    if (loginState === "signingIn") minecraftLoginFinished(false);
}
