package pl.powair.gios.sync;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GiosSyncPropertiesTest {

    @Test
    void stripsWhitespaceAroundVoivodeship() {
        GiosSyncProperties properties = new GiosSyncProperties(false, " ŚLĄSKIE \t");

        assertThat(properties.voivodeship()).isEqualTo("ŚLĄSKIE");
        assertThat(properties.hasVoivodeshipFilter()).isTrue();
    }

    @Test
    void blankVoivodeshipMeansNoFilter() {
        assertThat(new GiosSyncProperties(false, "   ").hasVoivodeshipFilter()).isFalse();
        assertThat(new GiosSyncProperties(false, null).hasVoivodeshipFilter()).isFalse();
    }
}
