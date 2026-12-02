package edu.lab4.fx;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.TreeMap;

public final class MarketTest {
    static void equal(Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(actual + " != " + expected);
    }
    interface Action { void run() throws Exception; }
    static void rejects(Action action) throws Exception {
        try { action.run(); }
        catch (IllegalArgumentException | IOException expected) { return; }
        throw new AssertionError("Expected invalid data to be rejected");
    }
    static String day(String date, String usd) {
        StringBuilder xml = new StringBuilder("<Cube time='" + date + "'>");
        for (String code : Market.CODES)
            if (!code.equals("EUR")) xml.append("<Cube currency='").append(code).append("' rate='")
                .append(code.equals("USD") ? usd : "1").append("'/>");
        return xml.append("</Cube>").toString();
    }
    static Market parse(String days) throws Exception {
        return Market.parse(("<Cube xmlns='http://www.ecb.int/vocabulary/2002-08-01/eurofxref'>" + days + "</Cube>")
            .getBytes(StandardCharsets.UTF_8));
    }
    public static void main(String[] args) throws Exception {
        LocalDate end = LocalDate.parse("2026-12-02");
        Market m = parse(day("2026-12-02","4") + day("2026-11-26","2") + day("2026-11-25","1") + day("2026-11-02","9"));
        TreeMap<LocalDate,BigDecimal> week = m.period(7,end,"EUR","USD");
        equal(week.size(),2); equal(m.period(30,end,"EUR","USD").size(),3);
        Market.Stats stats = new Market.Stats(week);
        equal(stats.min,new BigDecimal("2")); equal(stats.max,new BigDecimal("4"));
        equal(stats.mean,new BigDecimal("3")); equal(stats.change,new BigDecimal("2"));
        equal(stats.percent,new BigDecimal("100")); equal(stats.trend(),"Рост");
        equal(new Market.Stats(m.period(7,end,"USD","EUR")).trend(),"Падение");
        equal(new Market.Stats(m.period(7,end,"USD","USD")).trend(),"Без изменений");
        equal(m.rate(end,"USD","EUR"),new BigDecimal("0.25"));
        equal(Market.amount(" 2,5 "),new BigDecimal("2.5"));
        for(String bad:new String[]{"","0","-1","abc","1.2,3","NaN"}) rejects(() -> Market.amount(bad));
        rejects(() -> parse("")); rejects(() -> parse(day("2026-12-02","0")));
        rejects(() -> parse(day("2026-12-02","1") + day("2026-12-02","2")));
        rejects(() -> new Market.Stats(m.period(7,end.minusYears(2),"EUR","USD")));
        System.out.println("PASS: XML, pair rates, input, time windows, statistics, trends and empty history");
    }
}
