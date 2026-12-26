package io.github.janhalasa.jparepositories.select;

import io.github.janhalasa.jparepositories.ResultPage;
import io.github.janhalasa.jparepositories.model.Fetcher;
import io.github.janhalasa.jparepositories.model.OrderAttr;
import io.github.janhalasa.jparepositories.model.PredicateAndOrderBuilder;
import io.github.janhalasa.jparepositories.model.PredicateBuilder;
import io.github.janhalasa.jparepositories.model.QueryBuilder;
import io.github.janhalasa.jparepositories.model.ResultGraph;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NonUniqueResultException;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.PluralJoin;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public class Select<T> {

    private static final Logger LOGGER = LoggerFactory.getLogger(Select.class);

    private final Class<T> entityClass;
    private final EntityManager em;
    private Boolean distinct = null;
    private PredicateBuilder<T> predicateBuilder = null;
    private PredicateAndOrderBuilder<T> predicateAndOrderBuilder = null;
    private QueryBuilder<T> queryBuilder = null;
    private List<OrderAttr<T>> orderAttrs;
    private ResultGraph<T> resultGraph = null;
    private List<? extends Attribute<? super T, ?>> nodesToFetch;
    private boolean nodesToFetchOnly = false;
    private Fetcher<T> fetcher;
    private Integer limit = null;
    private Integer offset = null;

    public static <T> Select<T> from(Class<T> entityClass, EntityManager em) {
        return new Select<>(entityClass, em);
    }

    private Select(Class<T> entityClass, EntityManager em) {
        this.entityClass = entityClass;
        this.em = em;
    }

    public Select<T> distinct() {
        this.distinct = true;
        return this;
    }

    /**
     * Sets whether the query, including its count, is distinct.
     *
     * @param distinct {@code true} forces a distinct query, {@code false} forces a non-distinct one. With {@code null}
     *                 (default), only {@link #page} uses distinct, and only if the where clause contains a join which
     *                 may repeat entities. Use {@code false} to turn that off, for example to sort by a column
     *                 of a joined table, but then pages may repeat or miss entities and the total may be higher.
     */
    public Select<T> distinct(Boolean distinct) {
        this.distinct = distinct;
        return this;
    }

    // Select without a where clause returns everything, so the where methods must not accept a missing builder.
    public Select<T> where(PredicateBuilder<T> predicateBuilder) {
        verifyNoWhereMethodHasBeenCalled();
        this.predicateBuilder = Objects.requireNonNull(predicateBuilder, "predicateBuilder");
        return this;
    }

    public Select<T> whereAndOrder(PredicateAndOrderBuilder<T> predicateAndOrderBuilder) {
        verifyNoWhereMethodHasBeenCalled();
        this.predicateAndOrderBuilder = Objects.requireNonNull(predicateAndOrderBuilder, "predicateAndOrderBuilder");
        return this;
    }

    public Select<T> where(QueryBuilder<T> queryBuilder) {
        verifyNoWhereMethodHasBeenCalled();
        this.queryBuilder = Objects.requireNonNull(queryBuilder, "queryBuilder");
        return this;
    }

    private void verifyNoWhereMethodHasBeenCalled() {
        if (predicateBuilder != null || predicateAndOrderBuilder != null || queryBuilder != null) {
            throw new IllegalStateException("You cannot call multiple where() methods on a query");
        }
    }

    public Select<T> orderBy(OrderAttr<T> orderAttr) {
        this.orderAttrs = List.of(orderAttr);
        return this;
    }

    public Select<T> orderBy(OrderAttr<T> orderAttr1, OrderAttr<T> orderAttr2) {
        this.orderAttrs = List.of(orderAttr1, orderAttr2);
        return this;
    }

    public Select<T> orderBy(List<OrderAttr<T>> orderAttrs) {
        this.orderAttrs = orderAttrs;
        return this;
    }

    public Select<T> limit(int limit) {
        this.limit = limit;
        return this;
    }

    public Select<T> offset(int offset) {
        this.offset = offset;
        return this;
    }

    public Select<T> limitAndOffset(int limit, int offset) {
        this.limit = limit;
        this.offset = offset;
        return this;
    }

    /**
     * Configures the query to use a specific result graph for fetching data.
     * This method overrides any previously defined result graph or nodes to fetch.
     *
     * @param resultGraph the {@code ResultGraph<T>} object that defines the entity graph to be used
     *                    for fetching the query results.
     * @return the current {@code Select<T>} instance, allowing for method chaining to further configure the query.
     */
    public Select<T> fetch(ResultGraph<T> resultGraph) {
        if (this.resultGraph != null) {
            LOGGER.warn("Overriding previously defined result graph");
        }
        if (this.nodesToFetch != null) {
            LOGGER.warn("Overriding previously defined nodes to fetch");
            this.nodesToFetch = null;
        }
        this.resultGraph = resultGraph;
        return this;
    }

    /**
     * Configures a custom fetch strategy for the query using the provided {@code Fetcher}.
     * The {@code Fetcher} is a functional interface which facilitates the customization
     * of fetched associations or attributes by modifying the root entity graph.
     *
     * @param fetcher the {@code Fetcher<T>} implementation that defines the fetch strategy
     *                and specifies the attributes or relationships to be fetched
     *                in the query results.
     * @return the current instance of {@code Select<T>}, enabling method chaining for further query configuration.
     */
    public Select<T> fetch(Fetcher<T> fetcher) {
        this.fetcher = fetcher;
        return this;
    }

    /**
     * Sets a specific list of attributes to be fetched in the query. This method disables fetching of EAGER attributes.
     *
     * @param nodesToFetch the list of attributes represented by `Attribute&lt;T, ?&gt;` objects to be fetched. These attributes
     *                     define specific nodes in the entity graph to include in the fetch operation.
     * @return the current instance of `Select&lt;T&gt;`, enabling method chaining.
     */
    public Select<T> fetchOnly(List<? extends Attribute<? super T, ?>> nodesToFetch) {
        if (this.resultGraph != null) {
            LOGGER.warn("Overriding previously defined result graph");
            this.resultGraph = null;
        }
        if (this.nodesToFetch != null) {
            LOGGER.warn("Overriding previously defined nodes to fetch");
        }
        this.nodesToFetchOnly = true;
        this.nodesToFetch = nodesToFetch;
        return this;
    }

    /**
     * Sets the list of attributes to be fetched in addition to EAGER associations.
     * This method modifies the internal fetch configuration of the query.
     * It overrides any previously defined nodes to fetch or related result graph settings.
     *
     * @param nodesToFetch the list of attributes to be fetched, represented by `Attribute&lt;T, ?&gt;` objects.
     *                     These attributes define specific nodes in the entity graph to be fetched.
     * @return the current instance of `Select&lt;T&gt;` for method chaining.
     */
    public Select<T> fetchExtra(List<? extends Attribute<? super T, ?>> nodesToFetch) {
        if (this.resultGraph != null) {
            LOGGER.warn("Overriding previously defined result graph");
            this.resultGraph = null;
        }
        if (this.nodesToFetch != null) {
            LOGGER.warn("Overriding previously defined nodes to fetch");
        }
        this.nodesToFetchOnly = false;
        this.nodesToFetch = nodesToFetch;
        return this;
    }

    public TypedQuery<T> createQuery() {
        return this.createQuery(false);
    }

    private TypedQuery<T> createQuery(boolean paging) {
        final CriteriaBuilder cb = em.getCriteriaBuilder();
        final CriteriaQuery<T> q = cb.createQuery(entityClass);
        final Root<T> root = q.from(entityClass);
        final CriteriaQuery<T> criteriaQuery = q.select(root);

        applyWhere(criteriaQuery, cb, root, false);

        if (orderAttrs != null) {
            if (criteriaQuery.getOrderList() != null && !criteriaQuery.getOrderList().isEmpty()) {
                throw new IllegalStateException("Cannot mix orderAttrs and other ways of setting order.");
            }
            criteriaQuery.orderBy(orderAttrs.stream()
                    .map(orderAttr -> orderAttr.toOrderBy(root).toJpa(cb))
                    .collect(Collectors.toList()));
        }

        if (paging && (criteriaQuery.getOrderList() == null || criteriaQuery.getOrderList().isEmpty())) {
            LOGGER.warn("No ordering set. This may lead to unpredicable page results.");
        }

        if (this.fetcher != null) {
            // The FetchCreator must be called before creating a TypedQuery, otherwise it has no effect.
            fetcher.create(root);
        }

        // Must be set before creating a TypedQuery, otherwise it has no effect.
        // The database cuts pages by rows, so repeated entities would make pages incomplete.
        if (distinct != null) {
            criteriaQuery.distinct(distinct);
        } else if (paging && mayRepeatEntities(criteriaQuery, root)) {
            criteriaQuery.distinct(true);
        }

        final TypedQuery<T> typedQuery = em.createQuery(criteriaQuery);

        if (limit != null) {
            typedQuery.setMaxResults(limit);
        }
        if (offset != null) {
            typedQuery.setFirstResult(offset);
        }

        applyFetch(typedQuery);

        return typedQuery;
    }

    private void applyWhere(CriteriaQuery<?> criteriaQuery, CriteriaBuilder cb, Root<T> root, boolean omitSorting) {
        if (predicateBuilder != null) {
            criteriaQuery.where(predicateBuilder.build(cb, root));
        }
        if (predicateAndOrderBuilder != null) {
            predicateAndOrderBuilder.toQueryBuilder(false).build(cb, root, criteriaQuery, omitSorting);
        }
        if (queryBuilder != null) {
            queryBuilder.build(cb, root, criteriaQuery, omitSorting);
        }
    }

    private void applyFetch(TypedQuery<T> typedQuery) {
        ResultGraph<T> resultGraph = this.resultGraph;
        if (nodesToFetch != null) {
            EntityGraph<T> entityGraph = createEntityGraph(nodesToFetch);
            resultGraph = this.nodesToFetchOnly
                    ? ResultGraph.specifiedAssociationsOnly(entityGraph)
                    : ResultGraph.specifiedAndEagerAssociations(entityGraph);
        }
        if (resultGraph != null) {
            typedQuery.setHint(resultGraph.getType(), resultGraph.getEntityGraph());
        }
    }

    public Optional<T> optional() {
        List<T> resultList = this.createQuery().getResultList();
        if (resultList.isEmpty()) {
            return Optional.empty();
        }
        if (resultList.size() > 1) {
            throw new NonUniqueResultException("More than one result found: " + resultList.size());
        }
        return Optional.of(resultList.get(0));
    }

    public T single() {
        return this.createQuery().getSingleResult();
    }

    public List<T> list() {
        return this.createQuery().getResultList();
    }

    /**
     * Returns the requested page of results and the total count.
     * <p>
     * Don't fetch collections (to-many associations) in a paged query, no matter which fetch method is used. Hibernate
     * then loads all matching rows and cuts the page in memory, which may exhaust it. Load the collections lazily
     * in batches instead, see {@code hibernate.default_batch_fetch_size}. Fetching to-one associations is fine,
     * but a {@link Fetcher} must use {@code JoinType.LEFT} for optional ones. Otherwise, entities without
     * the association are missing in pages, but still included in the total count.
     *
     * @param pageNumber number of the page, starting with 1
     * @param pageSize maximum number of entities in the page
     */
    public ResultPage<T> page(int pageNumber, int pageSize) {
        if (pageNumber < 1) {
            throw new IllegalArgumentException("Page number must be 1 or higher: " + pageNumber);
        }
        if (pageSize < 1) {
            throw new IllegalArgumentException("Page size must be 1 or higher: " + pageSize);
        }
        final long firstResult = (pageNumber - 1L) * pageSize;
        if (firstResult > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Page number is too high: " + pageNumber + " (page size " + pageSize + ")");
        }

        final TypedQuery<T> typedQuery = this.createQuery(true);

        final List<T> resultList = typedQuery
                .setFirstResult((int) firstResult)
                .setMaxResults(pageSize)
                .getResultList();

        final long totalCount = this.count(true);

        return new ResultPage<>(totalCount, pageNumber, pageSize, resultList);
    }

    public long count() {
        return this.count(false);
    }

    private long count(boolean ignoreRepeatedEntities) {
        final CriteriaBuilder cb = em.getCriteriaBuilder();
        final CriteriaQuery<Long> q = cb.createQuery(Long.class);
        final Root<T> root = q.from(entityClass);
        applyWhere(q, cb, root, true);
        if (!q.getGroupList().isEmpty()) {
            // The query would return a count for each group instead of the total.
            throw new IllegalStateException("Counting and pagination don't support groupBy, use a subquery instead.");
        }
        // Counting distinct entities is slower, so it's used only when requested or when the where clause may repeat them.
        final boolean countDistinct = distinct != null
                ? distinct
                : q.isDistinct() || (ignoreRepeatedEntities && mayRepeatEntities(q, root));
        q.select(countDistinct ? cb.countDistinct(root) : cb.count(root));
        return em.createQuery(q)
                .getSingleResult();
    }

    private static boolean mayRepeatEntities(CriteriaQuery<?> criteriaQuery, Root<?> root) {
        return criteriaQuery.getRoots().size() > 1 || hasMultiplyingJoin(root);
    }

    // shortcut: joins created from cb.treat(...) are not visible here, such queries need an explicit distinct()
    private static boolean hasMultiplyingJoin(From<?, ?> from) {
        // Object, because Hibernate 6 entity joins don't implement Join. They can match many rows, too.
        for (Object join : from.getJoins()) {
            if (!(join instanceof Join) || join instanceof PluralJoin || hasMultiplyingJoin((Join<?, ?>) join)) {
                return true;
            }
        }
        return hasHiddenJoin(from);
    }

    // Since Hibernate 7, getJoins() leaves out entity joins and others without an attribute. JPA has no other way to get
    // them and the library doesn't depend on Hibernate, hence the reflection.
    private static boolean hasHiddenJoin(From<?, ?> from) {
        try {
            final List<?> joins = (List<?>) from.getClass().getMethod("getSqmJoins").invoke(from);
            return joins.stream().anyMatch(join -> !(join instanceof Join) || ((Join<?, ?>) join).getAttribute() == null);
        } catch (ReflectiveOperationException e) {
            return false; // Not Hibernate
        }
    }

    private EntityGraph<T> createEntityGraph(List<? extends Attribute<? super T, ?>> nodesToAdd) {
        EntityGraph<T> eg = em.createEntityGraph(entityClass);
        // By name, because the typed method doesn't accept attributes inherited from a superclass.
        nodesToAdd.forEach(attribute -> eg.addAttributeNodes(attribute.getName()));
        return eg;
    }
}
