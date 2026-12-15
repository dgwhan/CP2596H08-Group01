package com.example.logistics.location;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminUnitImporter {
    private static final String URL = "https://provinces.open-api.vn/api/v2/?depth=2";
    private final JdbcTemplate jdbc;

    record Ward(int code, String name) {}
    record Prov(int code, String name, List<Ward> wards) {}

    @Transactional
    public int importAll() {
        Prov[] data = RestClient.create().get().uri(URL).retrieve().body(Prov[].class);
        if(data == null ||  data.length != 34)
            throw new IllegalStateException("Unexpected data from the administractive units API.");

        int wards = 0;
        for (Prov p : data) {
            jdbc.update("""
                    insert into province(id, code, name) values (?, ?, ?)
                    on conflict (id) do update set name = excluded.name, updated_at = now()
                    """, p.code(), "%02d".formatted(p.code()), p.name()); // mã 2 chữ số như V8 và provinces.csv
            for(Ward w : p.wards()) {
                jdbc.update("""
                        insert into ward_catalog(id, province_id, code, name) values (?,?, ?, ?)
                        on conflict (id) do update set name = excluded.name, updated_at = now()
                        """, w.code(), p.code(), String.valueOf(w.code()), w.name());
                wards++;
            }
        }
        return wards;
    }
}
