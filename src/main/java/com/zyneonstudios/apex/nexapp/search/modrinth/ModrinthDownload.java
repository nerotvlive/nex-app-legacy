package com.zyneonstudios.apex.nexapp.search.modrinth;

import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.downloads.PackDownload;
import com.zyneonstudios.apex.nexapp.search.modrinth.resource.ModrinthResource;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collection;

public class ModrinthDownload extends PackDownload {
    public ModrinthDownload(ModrinthResource project, Collection<Download> files, Path basePath) throws MalformedURLException {
        super(project.getTitle(), URI.create(project.getUrl()).toURL(), basePath, files);
    }

    public ModrinthDownload(ModrinthResource project, Path basePath) throws MalformedURLException {
        this(project, null, basePath);
    }
}
