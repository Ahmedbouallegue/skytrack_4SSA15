package com.skytrack.iot.entity;

import com.influxdb.annotations.Column;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Station metadata. Measurements refer to a station by its logical ID.
 */
public class Station {

    public static final String ID_PATTERN = "[A-Za-z0-9_-]{1,64}";

    @NotNull
    @Pattern(regexp = ID_PATTERN)
    @Column(name = "id", tag = true)
    private String id;

    @NotBlank
    @Column(name = "name")
    private String name;

    public Station() {
    }

    public Station(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
