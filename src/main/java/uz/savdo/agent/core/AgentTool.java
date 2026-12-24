package uz.savdo.agent.core;

import java.util.List;
import java.util.Map;

/**
 * Agent ishlata oladigan bitta asbob.
 * Claude asbobni o'zi bajarmaydi: u faqat nomi va kiritma qiymatlarini aytadi,
 * {@link #run(Map)} ni esa bizning dastur chaqiradi.
 */
public interface AgentTool {

    /** Claude ko'radigan nom, masalan {@code top_products}. */
    String name();

    /** Claude asbobni qachon ishlatishni shu matndan biladi. */
    String description();

    /** JSON Schema "properties": maydon nomi → uning sxemasi. */
    Map<String, Object> properties();

    /** Majburiy maydonlar. */
    default List<String> required() {
        return List.of();
    }

    /**
     * Asbobni bajaradi. Natija Claude'ga matn bo'lib qaytadi.
     * Noto'g'ri kiritma uchun {@link IllegalArgumentException} tashlang:
     * Agent uni xato natija sifatida Claude'ga qaytaradi.
     */
    String run(Map<String, Object> input);
}
