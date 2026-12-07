package com.svg2three.scene;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SampleCatalogTest {

    @Test
    void loadsAllBuiltInSamplesAndValidatesThem() {
        SampleCatalog catalog = new SampleCatalog();
        var samples = catalog.list();

        assertThat(samples).hasSize(4);
        assertThat(samples).extracting(SampleCatalog.SampleSummary::id)
                .containsExactly("pump-skid", "tank-farm", "conveyor", "power-room");
        assertThat(samples).allSatisfy(sample -> {
            assertThat(sample.name()).isNotBlank();
            assertThat(sample.elements()).isGreaterThan(50);
            assertThat(sample.layers()).isGreaterThanOrEqualTo(10);
            assertThat(catalog.get(sample.id()).svg()).contains("<svg");
        });
    }
}
