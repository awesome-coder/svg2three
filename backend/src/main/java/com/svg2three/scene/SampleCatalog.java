package com.svg2three.scene;

import com.svg2three.scene.model.SceneDocument;
import com.svg2three.svg.SvgParser;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Built-in industrial SVG demos packaged with the backend. The catalogue is
 * loaded once at startup so each sample is also validated by the parser.
 */
@Service
public class SampleCatalog {

    public record SampleSummary(
            String id,
            String code,
            String name,
            String subtitle,
            String description,
            List<String> tags,
            String accent,
            int layers,
            int elements,
            int devices,
            int pipes
    ) {
    }

    public record SampleDetail(SampleSummary summary, String svg) {
    }

    private record Spec(String id, String code, String name, String subtitle, String description,
                        List<String> tags, String accent, String file) {
    }

    private static final List<Spec> SPECS = List.of(
            new Spec("pump-skid", "SKID-01", "主泵撬装单元", "PUMP SKID / P-101",
                    "双泵并联的润滑油撬装单元：底板、集管、阀门、泵体与就地控制柜，展示图层抬升与管路流光。",
                    List.of("泵组", "管路", "撬装", "2.5D"), "#4fd6c2", "pump-skid.svg"),
            new Spec("tank-farm", "TANK-02", "储罐区管廊", "TANK FARM / T-201~T-203",
                    "三座立式储罐与管廊网络：环形罐顶、阀门组和液位标注，适合展示大面积工业总图。",
                    List.of("储罐", "管廊", "液位", "总图"), "#e9b44c", "tank-farm.svg"),
            new Spec("conveyor", "CONV-03", "输送分拣线", "CONVEYOR / CV-301",
                    "辊筒输送与分拣工位：长条底板、旋转滚筒、驱动电机与包裹，展示动态旋转部件。",
                    List.of("输送", "滚筒", "电机", "动态"), "#82b5ff", "conveyor.svg"),
            new Spec("power-room", "PWR-04", "低压配电室", "POWER ROOM / MCC-01",
                    "低压配电与母线槽布置：柜体阵列、母排、桥架与警示标识，展示机柜类场景。",
                    List.of("配电", "母线", "机柜", "警示"), "#ff9366", "power-room.svg")
    );

    private final Map<String, SampleDetail> samples = new LinkedHashMap<>();

    public SampleCatalog() {
        for (Spec spec : SPECS) {
            String svg = read(spec.file());
            SceneDocument scene;
            try {
                scene = SvgParser.parse(svg, spec.name(), spec.description());
            } catch (RuntimeException ex) {
                throw new IllegalStateException("内置样例 " + spec.file() + " 解析失败: " + ex.getMessage(), ex);
            }
            SampleSummary summary = new SampleSummary(
                    spec.id(),
                    spec.code(),
                    spec.name(),
                    spec.subtitle(),
                    spec.description(),
                    spec.tags(),
                    spec.accent(),
                    scene.stats().layers(),
                    scene.stats().totalElements(),
                    scene.stats().devices(),
                    scene.stats().pipes()
            );
            samples.put(spec.id(), new SampleDetail(summary, svg));
        }
    }

    public List<SampleSummary> list() {
        List<SampleSummary> summaries = new ArrayList<>();
        for (SampleDetail detail : samples.values()) {
            summaries.add(detail.summary());
        }
        return summaries;
    }

    public SampleDetail get(String id) {
        SampleDetail detail = samples.get(id);
        if (detail == null) {
            throw new NoSuchElementException("未找到样例: " + id);
        }
        return detail;
    }

    private String read(String file) {
        try {
            ClassPathResource resource = new ClassPathResource("samples/" + file);
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取内置样例: " + file, ex);
        }
    }
}
