package ru.yandex.practicum.filmorate.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum MpaRating {
    G,
    PG,
    @JsonProperty("PG-13")
    PG_13,
    R,
    @JsonProperty("NC-17")
    NC_17
}
