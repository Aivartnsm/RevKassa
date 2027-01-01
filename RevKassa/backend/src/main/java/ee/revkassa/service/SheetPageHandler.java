package ee.revkassa.service;

import org.apache.poi.xssf.model.SharedStrings;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads one page of an .xlsx file row by row, so a big page is never in memory as a whole. Values come as they are
 * stored: a number (also a date) as BigDecimal, a Boolean, or a String; formulas give the result Excel last saved, and
 * an error ("#N/A") is a String. Empty cells are left out.
 */
class SheetPageHandler extends DefaultHandler {

    interface RowConsumer {
        // cells by column letters
        void accept(int row, Map<String, Object> cells);
    }

    private final SharedStrings sharedStrings;
    private final RowConsumer rowConsumer;
    private final StringBuilder text = new StringBuilder();

    private Map<String, Object> cells = new HashMap<>();
    private int row;
    private String column;
    private String cellType;
    private boolean readingText;

    SheetPageHandler(SharedStrings sharedStrings, RowConsumer rowConsumer) {
        this.sharedStrings = sharedStrings;
        this.rowConsumer = rowConsumer;
    }

    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
        switch (localName) {
            case "row" -> {
                // Both the row number and the cell address may be left out of the file: then they follow the one before
                String number = attributes.getValue("r");
                row = number == null ? row + 1 : Integer.parseInt(number);
                cells = new HashMap<>();
            }
            case "c" -> {
                String address = attributes.getValue("r");
                column = address == null ? null : address.replaceAll("\\d", "");
                cellType = attributes.getValue("t");
                text.setLength(0);
            }
            case "v", "t" -> readingText = true;
            default -> {
            }
        }
    }

    @Override
    public void characters(char[] characters, int start, int length) {
        if (readingText) {
            text.append(characters, start, length);
        }
    }

    @Override
    public void endElement(String uri, String localName, String qName) {
        switch (localName) {
            case "v", "t" -> readingText = false;
            case "c" -> addCell();
            case "row" -> rowConsumer.accept(row, cells);
            default -> {
            }
        }
    }

    private void addCell() {
        if (column == null || text.toString().isBlank()) {
            return;
        }
        Object value = toValue(text.toString());
        if (!(value instanceof String string) || !string.isBlank()) {
            cells.put(column, value);
        }
    }

    private Object toValue(String stored) {
        return switch (cellType) {
            case null -> new BigDecimal(stored.strip());
            case "n" -> new BigDecimal(stored.strip());
            case "b" -> stored.strip().equals("1");
            case "s" -> sharedStrings.getItemAt(Integer.parseInt(stored.strip())).getString();
            default -> stored;
        };
    }
}
