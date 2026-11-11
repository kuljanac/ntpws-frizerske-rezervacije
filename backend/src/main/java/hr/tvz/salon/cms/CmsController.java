package hr.tvz.salon.cms;

import hr.tvz.salon.cms.NewsService.Article;
import hr.tvz.salon.cms.NewsService.ArticleInput;
import hr.tvz.salon.cms.NewsService.Category;
import hr.tvz.salon.cms.NewsService.Created;
import hr.tvz.salon.cms.NewsService.Page;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cms")
class CmsController {
    private final NewsService news;

    CmsController(NewsService news) {
        this.news = news;
    }

    @GetMapping("/categories")
    public List<Category> categories() {
        return news.categories(false);
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public Created createCategory(@Valid @RequestBody CategoryInput input) {
        return news.createCategory(input.name());
    }

    @PutMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateCategory(@PathVariable @Positive long id, @Valid @RequestBody CategoryInput input) {
        news.updateCategory(id, input.name());
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable @Positive long id) {
        news.deleteCategory(id);
    }

    @GetMapping("/articles")
    public Page list(@RequestParam(defaultValue = "") @Size(max = 120) String q,
                     @RequestParam(required = false) @Positive Long categoryId,
                     @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                     @RequestParam(required = false) Boolean published) {
        return news.articles(q, categoryId, page, published);
    }

    @GetMapping("/articles/{id}")
    public Article article(@PathVariable @Positive long id) {
        return news.article(id, false);
    }

    @PostMapping("/articles")
    @ResponseStatus(HttpStatus.CREATED)
    public Created createArticle(@Valid @RequestBody ArticleInput input) {
        return news.createArticle(input);
    }

    @PutMapping("/articles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateArticle(@PathVariable @Positive long id, @Valid @RequestBody ArticleInput input) {
        news.updateArticle(id, input);
    }

    @PutMapping("/articles/{id}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setPublication(@PathVariable @Positive long id, @Valid @RequestBody Publication input) {
        news.setPublication(id, input.published());
    }

    @DeleteMapping("/articles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteArticle(@PathVariable @Positive long id) {
        news.deleteArticle(id);
    }

    record CategoryInput(@NotBlank @Size(max = 100) String name) {}
    record Publication(@NotNull Boolean published) {}
}
