-- Muudatus 2027-01-02 (B67): varasemate valvete õllede loendused.
-- Käivita pärast 2027-01-01_urituse-tasud-nouetena.sql ja enne uue versiooni käivitamist.
-- - valve_report_line: iga toote süsteemi kogus ja loetud kogus valve ajal.
-- Olemasolevad andmed ei muutu. Varasematel kannetel toodete kaupa ridu pole.

BEGIN;

CREATE TABLE valve_report_line (
    id              bigint  GENERATED ALWAYS AS IDENTITY,
    valve_report_id bigint  NOT NULL,
    -- järjekord, milles tooted valve lehel olid
    position        integer NOT NULL,
    product_id      bigint  NOT NULL,
    product_name    text    NOT NULL,
    expected_qty    integer NOT NULL,
    counted_qty     integer,
    CONSTRAINT valve_report_line_pk PRIMARY KEY (id),
    CONSTRAINT ck_valve_report_line_counted_qty CHECK (counted_qty >= 0)
);
ALTER TABLE valve_report_line ADD CONSTRAINT fk_valve_report_line_valve_report_id FOREIGN KEY (valve_report_id) REFERENCES valve_report (id);
ALTER TABLE valve_report_line ADD CONSTRAINT fk_valve_report_line_product_id FOREIGN KEY (product_id) REFERENCES product (id);
CREATE UNIQUE INDEX ux_valve_report_line_valve_report_id_product_id ON valve_report_line (valve_report_id, product_id);

COMMIT;
