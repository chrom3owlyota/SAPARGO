package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.ItemSize;
import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class ItemSizesTest {
    @Test void emptySizeIsOptionalAndPartialSizeNamesEveryMissingSide() {
        assertNull(ItemSizes.read(null));assertNull(ItemSizes.read(new ItemSize(null,null,null)));
        var error=assertThrows(ApiException.class,()->ItemSizes.read(new ItemSize(new BigDecimal("40"),null,null)));
        assertEquals(java.util.Set.of("size.widthCm","size.heightCm"),error.getFieldErrors().keySet());
    }
    @Test void rejectsZeroNegativeAndExcessPrecisionAndPreservesDecimalDimensions() {
        for(String value:java.util.List.of("0","-1","1.001","1000000")) {
            var number=new BigDecimal(value);
            assertThrows(ApiException.class,()->ItemSizes.read(new ItemSize(number,BigDecimal.ONE,BigDecimal.ONE)));
        }
        var value=ItemSizes.read(new ItemSize(new BigDecimal("40.50"),new BigDecimal("30"),new BigDecimal("20")));
        assertEquals("40.5 × 30 × 20 см",ItemSizes.label(value));
        assertEquals(new BigDecimal("40.50"),ItemSizes.view(value).lengthCm());
    }
}
