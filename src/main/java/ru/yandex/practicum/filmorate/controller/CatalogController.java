package ru.yandex.practicum.filmorate.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.MpaRating;
import ru.yandex.practicum.filmorate.storage.CatalogStorage;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CatalogController {
    private final CatalogStorage catalog;

    @GetMapping("/genres")
    public List<Genre> genres() {
        return catalog.findGenres();
    }

    @GetMapping("/genres/{id}")
    public Genre genre(@PathVariable int id) {
        return catalog.findGenre(id);
    }

    @GetMapping("/mpa")
    public List<MpaRating> ratings() {
        return catalog.findRatings();
    }

    @GetMapping("/mpa/{id}")
    public MpaRating rating(@PathVariable int id) {
        return catalog.findRating(id);
    }
}
