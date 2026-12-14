package hr.tvz.salon.cms;

import hr.tvz.salon.cms.NewsService.Article;
import hr.tvz.salon.cms.NewsService.Category;
import hr.tvz.salon.cms.NewsService.Page;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Javni API vijesti ({@code /api/news}): popis s pretragom, filtrom kategorije i straničenjem (1 do 20
 * vijesti po stranici), kategorije s objavljenim vijestima, detalj i slika. Uvijek prikazuje samo
 * objavljene vijesti; nacrt se ponaša kao nepostojeći (404). Upite izvodi {@link NewsService}.
 */
@RestController
@RequestMapping("/api/news")
class PublicNewsController {
    private final NewsService news;

    PublicNewsController(NewsService news) {
        this.news = news;
    }

    @GetMapping
    public Page list(@RequestParam(defaultValue = "") @Size(max = 120) String q,
                     @RequestParam(required = false) @Positive Long categoryId,
                     @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                     @RequestParam(defaultValue = "20") @Min(1) @Max(20) int size) {
        return news.articles(q, categoryId, page, size, true, null);
    }

    @GetMapping("/categories")
    public List<Category> categories() {
        return news.categories(true);
    }

    @GetMapping("/{id}")
    public Article article(@PathVariable @Positive long id) {
        return news.article(id, true, null);
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable @Positive long id) {
        return news.image(id, true, null).response();
    }
}
