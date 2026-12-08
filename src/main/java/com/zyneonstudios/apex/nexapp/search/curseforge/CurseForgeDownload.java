package com.zyneonstudios.apex.nexapp.search.curseforge;

import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.downloads.PackDownload;
import com.zyneonstudios.apex.nexapp.search.curseforge.resource.CurseForgeResource;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collection;

public class CurseForgeDownload extends PackDownload {
    public CurseForgeDownload(CurseForgeResource project, Collection<Download> files, Path basePath) throws MalformedURLException {
        super(project.getName(), URI.create(project.getUrl()).toURL(), basePath, files);
    }

    public CurseForgeDownload(CurseForgeResource project, Path basePath) throws MalformedURLException {
        this(project, null, basePath);
    }
}
