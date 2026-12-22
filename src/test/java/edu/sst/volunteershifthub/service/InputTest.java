package edu.sst.volunteershifthub.service;

import java.time.OffsetDateTime;
import java.util.List;

import edu.sst.volunteershifthub.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.*;

class InputTest {
    @Test
    void normalizesOnlyWholeTagsAndDeduplicatesCaseVariants() {
        assertThat(Input.tags(List.of(" Environment ", "environment", "Park Cleanup")))
                .containsExactly("environment", "park cleanup");
        assertThat(Input.tags(List.of())).isEmpty();
        assertThatThrownBy(() -> Input.tag("%%%")).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsReversedDatesAndUnboundedPages() {
        OffsetDateTime now = OffsetDateTime.parse("2030-04-01T15:30:00+05:30");
        assertThatThrownBy(() -> Input.DiscoveryFilter.of(null, now.plusDays(1), now))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Input.page(0, 101, Sort.by("id"))).isInstanceOf(ApiException.class);
        assertThat(Input.page(0, 100, Sort.by("id")).getPageSize()).isEqualTo(100);
    }
}
