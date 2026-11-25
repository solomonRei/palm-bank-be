package com.palm.iam;

import com.palm.iam.support.AbaRoutingNumber;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AbaRoutingNumberTest {

    @Test
    void checksumWithWeights371() {
        for (String good : new String[]{"011000015", "021000021", "026009593", "121000248", "111000025"}) {
            assertThat(AbaRoutingNumber.isValid(good)).as(good).isTrue();
        }
        for (String bad : new String[]{"011000016", "123456789", "02100002", "0210000211", "02100002A", "", null}) {
            assertThat(AbaRoutingNumber.isValid(bad)).as(String.valueOf(bad)).isFalse();
        }
    }
}
