package io.github.janhalasa.jparepositories;

import jakarta.persistence.Entity;

/**
 * @author Ján Halaša
 */
public class JpaUtils {

    public static String getEntityName(Class<?> entityClass) {
        final Entity entityAnnotation = entityClass.getAnnotation(Entity.class);
        if (entityAnnotation == null) {
            throw new IllegalArgumentException("Class " + entityClass.getName() + " is not a JPA entity.");
        }
        final String entityName = entityAnnotation.name();
        return !entityName.trim().isEmpty() ? entityName : entityClass.getSimpleName();
    }
}
