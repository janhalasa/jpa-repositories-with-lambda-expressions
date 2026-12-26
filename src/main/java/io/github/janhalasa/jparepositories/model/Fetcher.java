package io.github.janhalasa.jparepositories.model;

import jakarta.persistence.criteria.Root;

/**
 * Fetches associations using the {@link Root} object of a query.
 * <p>
 * {@code root.fetch(attribute)} is an inner join, so entities without the association are left out of the results,
 * but {@code count()} and the total count of a page still include them. If the association can be missing, use
 * {@code root.fetch(attribute, JoinType.LEFT)}.
 */
public interface Fetcher<T> {

    void create(Root<T> root);
}
