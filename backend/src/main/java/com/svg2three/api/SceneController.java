package com.svg2three.api;

import com.svg2three.scene.SampleCatalog;
import com.svg2three.scene.SampleCatalog.SampleDetail;
import com.svg2three.scene.SampleCatalog.SampleSummary;
import com.svg2three.scene.SceneService;
import com.svg2three.scene.model.SceneDocument;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api")
public class SceneController {

    private final SceneService sceneService;
    private final SampleCatalog sampleCatalog;

    public SceneController(SceneService sceneService, SampleCatalog sampleCatalog) {
        this.sceneService = sceneService;
        this.sampleCatalog = sampleCatalog;
    }

    @GetMapping("/samples")
    public List<SampleSummary> samples() {
        return sampleCatalog.list();
    }

    @GetMapping("/samples/{id}")
    public SampleDetail sample(@PathVariable String id) {
        return sampleCatalog.get(id);
    }

    @GetMapping(value = "/samples/{id}/image", produces = "image/svg+xml")
    public ResponseEntity<byte[]> sampleImage(@PathVariable String id) {
        SampleDetail detail = sampleCatalog.get(id);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .contentType(new MediaType("image", "svg+xml", StandardCharsets.UTF_8))
                .body(detail.svg().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/scene")
    public SceneDocument compile(@Valid @RequestBody SceneRequest request) {
        return sceneService.compile(request.svg(), request.name(), request.description());
    }

    @PostMapping("/scene/sample/{id}")
    public SceneDocument compileSample(@PathVariable String id) {
        SampleDetail detail = sampleCatalog.get(id);
        SceneDocument scene = sceneService.compile(
                detail.svg(), detail.summary().name(), detail.summary().description());
        return scene;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "ok",
                "service", "svg2three",
                "samples", sampleCatalog.list().size()
        );
    }
}
