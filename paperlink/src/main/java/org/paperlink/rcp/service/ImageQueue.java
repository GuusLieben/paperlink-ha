package org.paperlink.rcp.service;

import org.paperlink.rcp.image.ImageEncoder.EncodedImage;
import org.paperlink.rcp.storage.*;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

public final class ImageQueue {
    private final Repository repository;
    private final ConcurrentHashMap<String, ImageJob> jobs = new ConcurrentHashMap<>();

    public ImageQueue(Repository repository) { this.repository = repository; }

    public synchronized void load() {
        jobs.clear();
        jobs.putAll(repository.pendingJobs());
    }

    public ImageJob get(String mac) { return jobs.get(mac); }

    public synchronized ImageJob enqueue(String mac, EncodedImage image) {
        ImageJob job = new ImageJob(image.data(), image.kind());
        repository.saveImage(mac, job, image.preview());
        jobs.put(mac, job);
        return job;
    }

    public synchronized boolean complete(String mac, byte[] expectedVersion) {
        if (!repository.completeImage(mac, expectedVersion)) return false;
        jobs.computeIfPresent(mac, (key, job) -> Arrays.equals(job.version(), expectedVersion) ? null : job);
        return true;
    }
}
