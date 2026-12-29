package pro.gravit.utils.helper;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class IOHelperUrlDecodeStrictTest {
    @Test
    void decodesConsecutiveUtf8EscapesAsOneSequence() {
        assertEquals("/skins/€+.png", IOHelper.urlDecodeStrict("/skins/%E2%82%AC+.png"));
    }

    @Test
    void rejectsIncompleteOrNonHexEscapes() {
        assertNull(IOHelper.urlDecodeStrict("/file%"));
        assertNull(IOHelper.urlDecodeStrict("/file%2"));
        assertNull(IOHelper.urlDecodeStrict("/file%GG"));
    }

    @Test
    void rejectsMalformedUtf8Escapes() {
        assertNull(IOHelper.urlDecodeStrict("/file%C3%28"));
    }
}
