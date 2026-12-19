package com.codewalnut.searchhub.seed;

import java.util.ArrayList;
import java.util.List;

import com.codewalnut.searchhub.auth.UserAccount;
import com.codewalnut.searchhub.catalog.Category;
import com.codewalnut.searchhub.catalog.Product;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class CatalogDataInitializer implements ApplicationRunner {
    private static final Category[] CATEGORIES = Category.values();
    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;

    public CatalogDataInitializer(MongoTemplate mongo, PasswordEncoder passwordEncoder,
            @Value("${searchhub.seed.enabled:true}") boolean enabled) {
        this.mongo = mongo;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        mongo.indexOps(Product.class).ensureIndex(new Index().on("active", Sort.Direction.ASC)
                .on("nameKey", Sort.Direction.ASC).on("_id", Sort.Direction.ASC)
                .collation(Collation.simple()).named("active_name_id"));
        mongo.indexOps(Product.class).ensureIndex(new Index().on("active", Sort.Direction.ASC)
                .on("category", Sort.Direction.ASC).on("nameKey", Sort.Direction.ASC)
                .on("_id", Sort.Direction.ASC).collation(Collation.simple()).named("active_category_name_id"));
        if (!enabled)
            return;
        if (mongo.count(new Query(), Product.class) == 0) {
            List<Product> products = new ArrayList<>(50_007);
            for (int i = 0; i < 50_000; i++) {
                String name = "Item " + String.format(java.util.Locale.ROOT, "%05d", i);
                products.add(new Product("ITEM-" + String.format(java.util.Locale.ROOT, "%05d", i), name,
                        name.toLowerCase(java.util.Locale.ROOT), CATEGORIES[i % CATEGORIES.length],
                        100 + (i * 37 % 100_000), i % 11 != 0));
            }
            products.add(new Product("FIX-001", "Alpha Drill", "alpha drill", Category.TOOLS, 10_000, true));
            products.add(new Product("FIX-002", "Alpha Drill", "alpha drill", Category.TOOLS, 12_000, true));
            products.add(new Product("FIX-003", "Alpha Driver", "alpha driver", Category.TOOLS, 8_500, true));
            products.add(new Product("FIX-004", "Alpha Hidden", "alpha hidden", Category.TOOLS, 4_000, false));
            products.add(new Product("FIX-005", "A+B Adapter", "a+b adapter", Category.ELECTRONICS, 2_500, true));
            products.add(new Product("FIX-006", "AB Adapter", "ab adapter", Category.ELECTRONICS, 2_000, true));
            products.add(new Product("FIX-007", "Alpha Notebook", "alpha notebook", Category.OFFICE, 1_500, true));
            mongo.insert(products, Product.class);
        }
        seedUser("viewer", "ViewerDemo123!", "VIEWER");
        seedUser("admin", "AdminDemo123!", "ADMIN");
    }

    private void seedUser(String username, String password, String role) {
        Query query = Query.query(Criteria.where("_id").is(username));
        Update update = new Update().setOnInsert("passwordHash", passwordEncoder.encode(password))
                .setOnInsert("role", role);
        mongo.upsert(query, update, UserAccount.class);
    }
}
