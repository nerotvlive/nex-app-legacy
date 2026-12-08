import {ApplicationStatus, getApplicationStatus} from "@/assets/zyneonstudios/scripts/types";
import { api } from "@/api";

export const openExternal = (url: string) => {
    let target: URL;
    try { target = new URL(url); } catch { return; }
    if (!['http:', 'https:'].includes(target.protocol)) return;
    if (window.openUrl) {
        window.openUrl(target.href);
    } else {
        void api('/api/window/open-link', {method: 'POST', body: JSON.stringify({url: target.href})})
            .catch(() => window.open(target.href, '_blank', 'noopener,noreferrer'));
    }
};

export const reportIssue = async (title:string, issue:string) => {
    const applicationStatus:ApplicationStatus = await getApplicationStatus();

    const version = applicationStatus.version.number;
    const versionType = applicationStatus.version.type;
    const versionName = applicationStatus.version.name;

    const os = applicationStatus.system.os.name + " (" + applicationStatus.system.os.version + ")";
    const arch = applicationStatus.system.os.arch;

    const issueTitle = title;
    const issueBody = `##### NEX App information
* **Version Number:** ${version}
* **Version Build:** LEGACY
* **Version Type:** ${versionType}
* **Version Name:** ${versionName}

#### System information
* **Operating System:** ${os}
* **Architecture:** ${arch}

###### Do not change the auto generated system and application info above this line!
---

### Issue description:
${issue}
`;
    const githubUrl = `https://github.com/nerotvlive/nex-app/issues/new?labels=bug&title=${encodeURIComponent(issueTitle)}&body=${encodeURIComponent(issueBody)}`;
    openExternal(githubUrl);
};
