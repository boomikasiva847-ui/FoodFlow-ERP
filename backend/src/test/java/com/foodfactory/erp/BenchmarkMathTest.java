package com.foodfactory.erp;

import com.foodfactory.erp.util.Values;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BenchmarkMathTest {
    private static BigDecimal bd(String value) { return new BigDecimal(value); }

    @Test
    void weightedAverageAndProductionCostMatchBenchmark() {
        BigDecimal weightedFlour = bd("100").multiply(bd("42"))
                .add(bd("60").multiply(bd("45")))
                .divide(bd("160"), 4, RoundingMode.HALF_UP);
        assertEquals(bd("43.1250"), weightedFlour);

        BigDecimal materialCost = bd("40").multiply(weightedFlour)
                .add(bd("10.5").multiply(bd("140")))
                .add(bd("1.2").multiply(bd("200")))
                .add(bd("194").multiply(bd("2.5")))
                .add(bd("9").multiply(bd("15")));
        assertEquals(bd("4055.0000"), materialCost);

        BigDecimal totalCost = materialCost.add(bd("1200")).add(bd("600"));
        BigDecimal perPacket = totalCost.divide(bd("188"), 4, RoundingMode.HALF_UP);
        assertEquals(bd("5855.0000"), totalCost);
        assertEquals(bd("31.1436"), perPacket);
    }

    @Test
    void benchmarkYieldMaterialVarianceTaxAndReceivableMatch() {
        assertEquals(bd("-6.000"), Values.percent(bd("188"), bd("200")));
        assertEquals(bd("5.000"), Values.percent(bd("10.5"), bd("10")));

        BigDecimal taxable = bd("150").multiply(bd("50"));
        BigDecimal tax = Values.money(taxable.multiply(bd("5")).divide(bd("100"), 8, RoundingMode.HALF_UP));
        BigDecimal cgst = tax.divide(bd("2"), 2, RoundingMode.HALF_UP);
        BigDecimal sgst = tax.subtract(cgst);
        assertEquals(bd("7500"), taxable);
        assertEquals(bd("187.50"), cgst);
        assertEquals(bd("187.50"), sgst);
        assertEquals(bd("7875.00"), taxable.add(cgst).add(sgst));
        assertEquals(bd("3875.00"), taxable.add(cgst).add(sgst).subtract(bd("4000")));
        assertEquals(bd("32"), bd("120").subtract(bd("88")));
    }
}
