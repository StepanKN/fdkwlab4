package edu.lab4.fx;

import java.io.*;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

public final class Market {
    static final MathContext PRECISION = MathContext.DECIMAL128;
    static final List<String> CODES = Arrays.asList("EUR", "USD", "GBP", "CHF", "JPY", "RON");
    final TreeMap<LocalDate, Map<String, BigDecimal>> days = new TreeMap<>();

    static Market parse(byte[] bytes) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder parser = factory.newDocumentBuilder();
        parser.setEntityResolver((publicId, systemId) -> { throw new org.xml.sax.SAXException("Внешняя ссылка в XML"); });
        Document xml = parser.parse(new ByteArrayInputStream(bytes));
        if (xml.getDoctype() != null) throw new IOException("Неожиданный тип документа");
        NodeList nodes = xml.getElementsByTagNameNS("http://www.ecb.int/vocabulary/2002-08-01/eurofxref", "Cube");
        Market market = new Market();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element day = (Element) nodes.item(i);
            if (!day.hasAttribute("time")) continue;
            LocalDate date = LocalDate.parse(day.getAttribute("time"));
            Map<String, BigDecimal> values = new HashMap<>();
            values.put("EUR", BigDecimal.ONE);
            for (Node n = day.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof Element)) continue;
                Element quote = (Element)n;
                String code = quote.getAttribute("currency");
                if (!CODES.contains(code)) continue;
                BigDecimal rate = new BigDecimal(quote.getAttribute("rate"));
                if (rate.signum() <= 0 || values.put(code, rate) != null)
                    throw new IOException("Некорректный курс " + code);
            }
            if (!values.keySet().containsAll(CODES) || market.days.put(date, values) != null)
                throw new IOException("Неполная или повторная публикация");
        }
        if (market.days.isEmpty()) throw new IOException("В ответе нет публикаций");
        return market;
    }

    static BigDecimal amount(String input) {
        String value = input.trim().replace(',', '.');
        if (!value.matches("[0-9]+(\\.[0-9]+)?") || value.length() > 30)
            throw new IllegalArgumentException("Введите положительную сумму до 30 символов");
        BigDecimal number = new BigDecimal(value);
        if (number.signum() <= 0) throw new IllegalArgumentException("Сумма должна быть больше нуля");
        return number;
    }

    BigDecimal rate(LocalDate date, String from, String to) {
        Map<String, BigDecimal> values = days.get(date);
        return values.get(to).divide(values.get(from), PRECISION);
    }

    TreeMap<LocalDate, BigDecimal> period(int length, LocalDate end, String from, String to) {
        TreeMap<LocalDate, BigDecimal> series = new TreeMap<>();
        for (LocalDate date : days.subMap(end.minusDays(length - 1), true, end, true).keySet())
            series.put(date, rate(date, from, to));
        return series;
    }

    static final class Stats {
        final BigDecimal min, max, mean, change, percent;
        Stats(SortedMap<LocalDate, BigDecimal> series) {
            if (series.isEmpty()) throw new IllegalArgumentException("Нет публикаций за период");
            min = Collections.min(series.values());
            max = Collections.max(series.values());
            BigDecimal sum = BigDecimal.ZERO;
            for (BigDecimal value : series.values()) sum = sum.add(value);
            mean = sum.divide(BigDecimal.valueOf(series.size()), PRECISION);
            BigDecimal first = series.get(series.firstKey());
            change = series.get(series.lastKey()).subtract(first);
            percent = change.movePointRight(2).divide(first, PRECISION);
        }
        String trend() {
            if (change.signum() > 0) return "Рост";
            if (change.signum() < 0) return "Падение";
            return "Без изменений";
        }
    }
}
