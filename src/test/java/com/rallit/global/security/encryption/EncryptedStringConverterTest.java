package com.rallit.global.security.encryption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rallit.global.config.EncryptionProperties;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class EncryptedStringConverterTest {
  private static final String VALUE = "110123456789";
  private final EncryptedStringConverter converter = converter(key(32, 1));

  @Test
  void restoresTheValueAndEncryptsItDifferentlyEachTime() {
    String first = converter.convertToDatabaseColumn(VALUE);
    String second = converter.convertToDatabaseColumn(VALUE);

    assertThat(first).isNotEqualTo(second).doesNotContain(VALUE);
    assertThat(converter.convertToEntityAttribute(first)).isEqualTo(VALUE);
    assertThat(converter.convertToEntityAttribute(second)).isEqualTo(VALUE);
  }

  @Test
  void rejectsChangedValuesAndOtherKeys() {
    String stored = converter.convertToDatabaseColumn(VALUE);
    byte[] changed = Base64.getDecoder().decode(stored);
    changed[changed.length - 1] ^= 1;

    assertThatThrownBy(() -> converter.convertToEntityAttribute(Base64.getEncoder().encodeToString(changed)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> converter(key(32, 2)).convertToEntityAttribute(stored))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void acceptsOnly256BitKeys() {
    assertThatThrownBy(() -> converter(key(16, 1))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> converter(key(33, 1))).isInstanceOf(IllegalArgumentException.class);
  }

  private static EncryptedStringConverter converter(String key) {
    return new EncryptedStringConverter(new EncryptionProperties(key));
  }

  private static String key(int length, int fill) {
    byte[] bytes = new byte[length];
    java.util.Arrays.fill(bytes, (byte) fill);
    return Base64.getEncoder().encodeToString(bytes);
  }
}
