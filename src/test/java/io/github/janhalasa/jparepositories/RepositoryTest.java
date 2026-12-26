package io.github.janhalasa.jparepositories;

import io.github.janhalasa.jparepositories.entity.Car;
import io.github.janhalasa.jparepositories.entity.CarModel;
import io.github.janhalasa.jparepositories.entity.CarModel_;
import io.github.janhalasa.jparepositories.entity.Car_;
import io.github.janhalasa.jparepositories.entity.ManufacturingPlant;
import io.github.janhalasa.jparepositories.entity.ManufacturingPlant_;
import io.github.janhalasa.jparepositories.entity.Vendor;
import io.github.janhalasa.jparepositories.entity.Vendor_;
import io.github.janhalasa.jparepositories.model.Fetcher;
import io.github.janhalasa.jparepositories.model.OrderAttr;
import io.github.janhalasa.jparepositories.model.OrderBy;
import io.github.janhalasa.jparepositories.model.PredicateAndOrder;
import io.github.janhalasa.jparepositories.model.PredicateAndOrderBuilder;
import io.github.janhalasa.jparepositories.model.PredicateBuilder;
import io.github.janhalasa.jparepositories.model.QueryBuilder;
import io.github.janhalasa.jparepositories.model.ResultGraph;
import io.github.janhalasa.jparepositories.repository.CarModelRepository;
import io.github.janhalasa.jparepositories.repository.CarRepository;
import io.github.janhalasa.jparepositories.repository.VendorRepository;
import io.github.janhalasa.jparepositories.select.Select;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.NonUniqueResultException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import org.hibernate.query.criteria.JpaEntityJoin;
import org.hibernate.query.criteria.JpaRoot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 *
 * @author janhalasa
 */
public class RepositoryTest {

	private static final String RENAULT = "Renault";

	private static EntityManagerFactory entityManagerFactory;

	private EntityManager em;
	private PersistenceUnitUtil unitUtil;

	private VendorRepository vendorRepository;
	private CarRepository carRepository;
	private CarModelRepository carModelRepository;

	@BeforeAll
	static void beforeAll() {
		entityManagerFactory = Persistence.createEntityManagerFactory("default");
	}

	@AfterAll
	static void afterAll() {
		entityManagerFactory.close();
	}

	@BeforeEach
	void beforeEach() {
		this.em = entityManagerFactory.createEntityManager();
		this.unitUtil = entityManagerFactory.getPersistenceUnitUtil();

		this.vendorRepository = new VendorRepository(this.em);
		this.carRepository = new CarRepository(this.em);
		this.carModelRepository = new CarModelRepository(this.em);
	}

	@AfterEach
	void afterEach() {
		this.em.close();
	}

	@Test
	void testPaginationAndLoadGraph() {
		rollback(() -> {
			final int pageNumber = 1;
			final int pageSize = 7;

			Vendor vendor = vendorRepository.loadByName(RENAULT);
			assertFalse(unitUtil.isLoaded(vendor.getModels()));
			Set<CarModel> models = vendor.getModels();
			assertEquals(3, models.size());

			final ResultPage<Vendor> vendorResultPage = vendorRepository.pageWhereNameContainsA(pageNumber, pageSize);
			assertEquals(11, vendorResultPage.getTotalCount());
			assertEquals(pageNumber, vendorResultPage.getPageNumber());
			assertEquals(pageSize, vendorResultPage.getPageSize());
			assertEquals(pageSize, vendorResultPage.getResults().size());

			vendorResultPage.getResults().forEach(vendorFromPage ->
				assertTrue(unitUtil.isLoaded(vendorFromPage.getModels()))
			);
		});
	}

	@Test
	void fetchGraphIgnoresEagerAssociations() {
		Vendor vendor = this.vendorRepository.loadWithModelsAndWithoutManufacturingPlants(1000L);
		assertTrue(unitUtil.isLoaded(vendor.getModels()));
		assertFalse(unitUtil.isLoaded(vendor.getManufacturingPlants()));
	}

	@Test
	void loadGraphIncludesEagerAssociations() {
		Vendor vendor = this.vendorRepository.loadWithModelsAndManufacturingPlants(1000L);
		assertTrue(unitUtil.isLoaded(vendor.getModels()));
		assertTrue(unitUtil.isLoaded(vendor.getManufacturingPlants()));
	}

	@Test
	void testVersionAwareLoad() {
		rollback(() -> {
			Vendor renault = vendorRepository.loadByName(RENAULT);
			Assertions.assertThrows(
					OptimisticLockException.class,
					() -> vendorRepository.loadByPk(renault.getId(), renault.getVersion() + 1));
		});
	}

	@Test
	void testFindWhereAndOrderByWithLoadGraph() {
		rollback(() -> {
			List<Vendor> vendors = vendorRepository.findLikeNameOrderByNameAndFetchModels("e");
			assertEquals(
					List.of("Mercedes", "Peugeot", "Renault", "Seat", "Tesla", "Volkswagen"),
					vendors.stream().map(Vendor::getName).collect(Collectors.toList()));
			vendors.forEach(vendor -> assertTrue(unitUtil.isLoaded(vendor.getModels())));
		});
	}

	@Test
	void testFindWithMultiplePredicates() {
		rollback(() -> {
			Vendor renault = this.vendorRepository.loadByName(RENAULT);
			List<Car> cars = this.carRepository.findByVendorAndColor(renault, "green");
			assertEquals(3, cars.size());
		});
	}

	@Test
	void testLoadFailsOnNonUniqueResult() {
		rollback(() ->
			Assertions.assertThrows(
					NonUniqueResultException.class,
					() -> this.carRepository.loadByColor("green"))
		);
	}

	@Test
	void testLoadReturnsValueOnUniqueResult() {
		rollback(() -> {
			String color = "red";
			Car car = this.carRepository.loadByColor(color);
			assertEquals(
					color,
					car.getColor());
		});
	}

	@Test
	void givenUniqueResultExists_whenSelect_thenResultReturned() {
		rollback(() -> {
			String color = "red";
			Car car = this.carRepository.loadWithSelectByColor(color);
			assertEquals(
					color,
					car.getColor());
		});
	}

	@Test
	void testGetFailsOnNonUniqueResult() {
		rollback(() -> Assertions.assertThrows(
				NonUniqueResultException.class,
				() -> RepositoryTest.this.carRepository.getByColor("green")));
	}

	@Test
	void givenNonUniqueResults_whenLoadWithSelect_thenFails() {
		rollback(() -> Assertions.assertThrows(
				NonUniqueResultException.class,
				() -> RepositoryTest.this.carRepository.loadWithSelectByColor("green")));
	}

	@Test
	void givenNonUniqueResults_whenFindWithSelect_thenAllResultsReturned() {
		rollback(() -> {
			String color1 = "green";
			String color2 = "red";
			List<CarModel> models = this.carModelRepository.findWithSelectByCarColors(color1, color2, false);
			assertEquals(
					3,
					models.size());
		});
	}

	@Test
	void testGetReturnsEmptyWhenNotFound() {
		rollback(() -> assertEquals(
				Optional.empty(),
				this.carRepository.getByColor("yellowgreen")));
	}

	@Test
	void testGetReturnsValueOnUniqueResult() {
		rollback(() -> {
			String color = "red";
			Car car = this.carRepository.getByColor(color).get();
			assertEquals(
					color,
					car.getColor());
		});
	}

	@Test
	void givenUniqueResult_whenSelect_thenResultReturned() {
		rollback(() -> {
			String color = "red";
			Car car = this.carRepository.getWithSelectByColor(color).get();
			assertEquals(
					color,
					car.getColor());
		});
	}

	@Test
	void givenQueryWithJoins_whenPageWhere_thenCorrectCountCalculated() {
		int pageNumber = 1;
		int pageSize = 100;
		int expectedTotalCount = 1;
		ResultPage<Vendor> vendorResultPage = this.vendorRepository.pageWhereModelNameContainsA(pageNumber, pageSize);
		assertEquals(pageNumber, vendorResultPage.getPageNumber());
		assertEquals(pageSize, vendorResultPage.getPageSize());
		assertEquals(expectedTotalCount, vendorResultPage.getTotalCount());
		assertEquals(expectedTotalCount, vendorResultPage.getResults().size());
	}

	@Test
	void givenMoreThanPageRecords_whenSelectPage_thenCorectResultReturned() {
		int pageNumber = 1;
		int pageSize = 100;
		int expectedTotalCount = 11;
		ResultPage<Vendor> vendorResultPage = this.vendorRepository.selectPageWhereNameContainsA(pageNumber, pageSize);
		assertEquals(pageNumber, vendorResultPage.getPageNumber());
		assertEquals(pageSize, vendorResultPage.getPageSize());
		assertEquals(expectedTotalCount, vendorResultPage.getTotalCount());
		assertEquals(expectedTotalCount, vendorResultPage.getResults().size());
	}

	@Test
	void whenCount_thenCorrectNumberReturned() {
		long count = this.vendorRepository.selectCountWhereNameContains("a");
		assertEquals(11, count);
	}

	@Test
	void whenSelectAll_thenAllResultsReturned() {
		List<Vendor> vendors = this.vendorRepository.selectAll();
		assertEquals(16, vendors.size());
	}

	@Test
	void givenLimitAndOffset_whenSelect_thenOffsetRowsSkippedAndLimitKept() {
		List<Long> ids = Select.from(Vendor.class, em)
				.orderBy(OrderAttr.asc(Vendor_.id))
				.limit(3)
				.offset(5)
				.list()
				.stream().map(Vendor::getId).collect(Collectors.toList());
		assertEquals(List.of(1005L, 1006L, 1007L), ids);
	}

	@Test
	void givenJoinWithDuplicateRows_whenDistinctPage_thenPagesAreFull() {
		// Model 1 has both a red and a green car, so the join returns it twice.
		PredicateBuilder<CarModel> redOrGreen = (cb, root) ->
				root.join(CarModel_.cars).get(Car_.color).in("red", "green");

		assertPages(pageNumber -> Select.from(CarModel.class, em)
				.where(redOrGreen)
				.orderBy(OrderAttr.asc(CarModel_.id))
				.distinct()
				.page(pageNumber, 2));
		assertPages(pageNumber -> carModelRepository.pageWhere(
				(cb, root) -> new PredicateAndOrder(redOrGreen.build(cb, root), OrderBy.asc(root.get(CarModel_.id))),
				pageNumber,
				2,
				true,
				null));
	}

	@Test
	void givenQueryBuilderSetsDistinct_whenQueried_thenDistinctKept() {
		QueryBuilder<CarModel> distinctQuery = (cb, root, query, omitSorting) -> {
			query.where(root.join(CarModel_.cars).get(Car_.color).in("red", "green"));
			query.distinct(true);
		};
		assertEquals(2, Select.from(CarModel.class, em).where(distinctQuery).limit(2).list().size());
		assertEquals(2, carModelRepository.createQuery(distinctQuery, null).setMaxResults(2).getResultList().size());
	}

	@Test
	void givenQueryBuilderSetsDistinct_whenCount_thenEntitiesCountedOnce() {
		QueryBuilder<CarModel> distinctQuery = (cb, root, query, omitSorting) -> {
			query.where(root.join(CarModel_.cars).get(Car_.color).in("red", "green"));
			query.distinct(true);
		};
		assertEquals(3, Select.from(CarModel.class, em).where(distinctQuery).count());
		assertEquals(4, Select.from(CarModel.class, em).where(distinctQuery).distinct(false).count());
		assertEquals(3, carModelRepository.countWhere(distinctQuery, false));
	}

	@Test
	void whenFetchOnly_thenOnlyGivenAssociationsLoaded() {
		Vendor vendor = selectRenault().fetchOnly(List.of(Vendor_.models)).single();
		assertTrue(unitUtil.isLoaded(vendor.getModels()));
		assertFalse(unitUtil.isLoaded(vendor.getManufacturingPlants()));
	}

	@Test
	void whenFetchExtra_thenGivenAndEagerAssociationsLoaded() {
		Vendor vendor = selectRenault().fetchExtra(List.of(Vendor_.models)).single();
		assertTrue(unitUtil.isLoaded(vendor.getModels()));
		assertTrue(unitUtil.isLoaded(vendor.getManufacturingPlants()));
	}

	@Test
	void givenInheritedAttribute_whenFetched_thenLoaded() {
		assertFalse(unitUtil.isLoaded(selectRenault().single().getTags()));
		em.clear();
		assertTrue(unitUtil.isLoaded(selectRenault().fetchOnly(List.of(Vendor_.tags)).single().getTags()));
		em.clear();
		Vendor vendor = selectRenault().fetchExtra(List.of(Vendor_.tags, Vendor_.models)).single();
		assertTrue(unitUtil.isLoaded(vendor.getTags()));
		assertTrue(unitUtil.isLoaded(vendor.getModels()));
		em.clear();
		ResultGraph<Vendor> graph = ResultGraph.specifiedAssociationsOnly(
				vendorRepository.createEntityGraph(List.of(Vendor_.tags)));
		assertTrue(unitUtil.isLoaded(vendorRepository.loadByPk(1000L, graph).getTags()));
	}

	@Test
	void whenFetcher_thenGivenAssociationLoaded() {
		Fetcher<Vendor> models = root -> root.fetch(Vendor_.models);
		assertTrue(unitUtil.isLoaded(selectRenault().fetch(models).single().getModels()));
	}

	@Test
	void givenMissingToOneAssociation_whenPageWithLeftFetch_thenEntitiesKept() {
		// Plants in the test data have no vendor.
		ResultPage<ManufacturingPlant> page = Select.from(ManufacturingPlant.class, em)
				.orderBy(OrderAttr.asc(ManufacturingPlant_.id))
				.fetch((Fetcher<ManufacturingPlant>) root -> root.fetch(ManufacturingPlant_.vendor, JoinType.LEFT))
				.page(1, 10);
		assertEquals(2, page.getResults().size());
		assertEquals(2, page.getTotalCount());
	}

	@Test
	void whenRemoveWhere_thenOnlyMatchingEntitiesRemoved() {
		rollback(() -> {
			assertEquals(1, carRepository.removeByColor("red"));
			assertEquals(
					Set.of(2L, 3L, 4L, 5L, 6L),
					carRepository.findAll().stream().map(Car::getId).collect(Collectors.toSet()));
		});
	}

	@Test
	void givenNullPredicate_whenRemoveWhere_thenFailsInsteadOfRemovingEverything() {
		rollback(() -> {
			assertThrows(NullPointerException.class, () -> carRepository.removeWhere((cb, root) -> null));
			assertEquals(6, carRepository.findAll().size());
		});
	}

	@Test
	void whenPersistMergeAndRemove_thenChangesStored() {
		rollback(() -> {
			Vendor vendor = new Vendor("Lada");
			vendorRepository.persist(vendor);
			flushAndClear();
			assertEquals("Lada", vendorRepository.loadByPk(vendor.getId()).getName());

			em.clear();
			vendor.setName("Tatra");
			vendorRepository.merge(vendor);
			flushAndClear();
			Vendor merged = vendorRepository.loadByPk(vendor.getId());
			assertEquals("Tatra", merged.getName());

			vendorRepository.remove(merged);
			flushAndClear();
			assertEquals(Optional.empty(), vendorRepository.getByPk(vendor.getId()));
			assertEquals(16, vendorRepository.findAll().size());
		});
	}

	@Test
	void whenRemoveByPk_thenOnlyThatEntityRemoved() {
		rollback(() -> {
			carModelRepository.removeByPk(4L);
			carModelRepository.removeByPk(-1L); // Not existing, ignored
			flushAndClear();
			assertEquals(
					Set.of(1L, 2L, 3L),
					carModelRepository.findAll().stream().map(CarModel::getId).collect(Collectors.toSet()));
		});
	}

	private void flushAndClear() {
		em.flush();
		em.clear();
	}

	private Select<Vendor> selectRenault() {
		return Select.from(Vendor.class, em).where((cb, root) -> cb.equal(root.get(Vendor_.name), RENAULT));
	}

	@Test
	void givenWhereAndOrder_whenPageAndCount_thenSortedPageAndTotalReturned() {
		Select<Vendor> select = Select.from(Vendor.class, em).whereAndOrder((cb, root) -> new PredicateAndOrder(
				cb.like(root.get(Vendor_.name), "%a%"),
				OrderBy.desc(root.get(Vendor_.id))));
		assertEquals(11, select.count());
		ResultPage<Vendor> page = select.page(1, 2);
		assertEquals(11, page.getTotalCount());
		assertEquals(List.of(1015L, 1014L), page.getResults().stream().map(Vendor::getId).collect(Collectors.toList()));
	}

	@Test
	void givenOrderWithoutPredicate_whenWhereAndOrder_thenAllResultsSorted() {
		List<Vendor> vendors = Select.from(Vendor.class, em)
				.whereAndOrder((cb, root) -> new PredicateAndOrder(List.of(OrderBy.desc(root.get(Vendor_.id)))))
				.list();
		assertEquals(16, vendors.size());
		assertEquals(1015L, vendors.get(0).getId());
	}

	@Test
	void givenSortingQueryBuilder_whenCount_thenSortingOmitted() {
		QueryBuilder<Vendor> sortedQuery = (cb, root, query, omitSorting) -> {
			if (!omitSorting) {
				query.orderBy(cb.asc(root.get(Vendor_.name)));
			}
		};
		assertEquals(16, Select.from(Vendor.class, em).where(sortedQuery).count());
	}

	@Test
	void givenTooHighPageNumber_whenPage_thenFails() {
		Select<Vendor> select = Select.from(Vendor.class, em).orderBy(OrderAttr.asc(Vendor_.id));
		// As an int, the offset would overflow to 4 and a page from the start of the table would be returned.
		assertThrows(IllegalArgumentException.class, () -> select.page(42_949_674, 100));
		// The highest possible offset still works.
		assertEquals(List.of(), select.page(Integer.MAX_VALUE, 1).getResults());
	}

	@Test
	void givenNoQueryBuilder_whenQueried_thenFailsInsteadOfReturningEverything() {
		assertThrows(NullPointerException.class, () -> carModelRepository.find(null));
		assertThrows(NullPointerException.class, () -> carModelRepository.countWhere((QueryBuilder<CarModel>) null, false));

		Select<Vendor> select = Select.from(Vendor.class, em);
		assertThrows(NullPointerException.class, () -> select.where((PredicateBuilder<Vendor>) null));
		assertThrows(NullPointerException.class, () -> select.where((QueryBuilder<Vendor>) null));
		assertThrows(NullPointerException.class, () -> select.whereAndOrder(null));
	}

	@Test
	void givenJoinWithDuplicateRows_whenCountWhere_thenEntitiesCountedOnceOnlyIfDistinct() {
		PredicateBuilder<CarModel> redOrGreen = (cb, root) ->
				root.join(CarModel_.cars).get(Car_.color).in("red", "green");
		assertEquals(4, carModelRepository.countWhere(redOrGreen));
		assertEquals(3, carModelRepository.countWhere(redOrGreen, true));
	}

	@Test
	void givenGroupBy_whenCountOrPage_thenFailsInsteadOfReturningWrongTotal() {
		QueryBuilder<CarModel> moreThanOneCar = (cb, root, query, omitSorting) -> {
			Join<CarModel, Car> car = root.join(CarModel_.cars);
			query.groupBy(root.get(CarModel_.id), root.get(CarModel_.name), root.get(CarModel_.vendor));
			query.having(cb.gt(cb.count(car), 1));
		};
		assertEquals(2, Select.from(CarModel.class, em).where(moreThanOneCar).list().size());
		assertThrows(IllegalStateException.class, () -> Select.from(CarModel.class, em).where(moreThanOneCar).count());
		assertThrows(IllegalStateException.class, () -> Select.from(CarModel.class, em).where(moreThanOneCar).page(1, 10));
		assertThrows(IllegalStateException.class, () -> carModelRepository.countWhere(moreThanOneCar, false));
	}

	@Test
	void givenEmptyOrder_whenPageWhere_thenFails() {
		Assertions.assertThrows(
				IllegalArgumentException.class,
				() -> carModelRepository.pageWhere((cb, root) -> new PredicateAndOrder(List.of()), 1, 2));
	}

	@Test
	void givenWhereAlreadySet_whenWhereSetAgain_thenExceptionIsThrown() {
		PredicateBuilder<Vendor> renault = (cb, root) -> cb.equal(root.get(Vendor_.name), RENAULT);
		PredicateAndOrderBuilder<Vendor> containsA = (cb, root) -> new PredicateAndOrder(
				cb.like(root.get(Vendor_.name), "%a%"),
				OrderBy.desc(root.get(Vendor_.id)));
		QueryBuilder<Vendor> all = (cb, root, query, omitSorting) -> {};

		assertThrows(IllegalStateException.class, () -> Select.from(Vendor.class, em).whereAndOrder(containsA).where(renault).list().size());
	}

	@Test
	void givenJoinWithDuplicateRows_whenPageWithoutDistinct_thenTotalCountsEntitiesOnce() {
		Select<CarModel> select = Select.from(CarModel.class, em)
				.where((cb, root) -> root.join(CarModel_.cars).get(Car_.color).in("red", "green"))
				.orderBy(OrderAttr.asc(CarModel_.id));
		ResultPage<CarModel> page = select.page(1, 10);
		assertEquals(3, page.getResults().size());
		assertEquals(3, page.getTotalCount());
		assertEquals(4, select.count());
	}

	@Test
	void givenNestedCollectionJoin_whenPageWithoutDistinct_thenTotalCountsEntitiesOnce() {
		assertEquals(6, Select.from(Car.class, em)
				.where((cb, root) -> root.join(Car_.model).join(CarModel_.cars).get(Car_.id).isNotNull())
				.orderBy(OrderAttr.asc(Car_.id))
				.page(1, 10)
				.getTotalCount());
	}

	@Test
	void givenSecondRoot_whenPageWithoutDistinct_thenTotalCountsEntitiesOnce() {
		QueryBuilder<CarModel> secondRoot = (cb, root, query, omitSorting) ->
				query.where(cb.equal(query.from(Car.class).get(Car_.model), root));
		assertEquals(3, Select.from(CarModel.class, em).where(secondRoot).page(1, 10).getTotalCount());
	}

	@Test
	void givenHibernateEntityJoin_whenDistinctPage_thenTotalCountsEntitiesOnce() {
		QueryBuilder<CarModel> entityJoin = (cb, root, query, omitSorting) -> {
			JpaEntityJoin<CarModel, Car> car = ((JpaRoot<CarModel>) root).join(Car.class);
			car.on(cb.equal(car.get(Car_.model), root));
		};
		assertEquals(3, Select.from(CarModel.class, em).where(entityJoin).distinct().page(1, 10).getTotalCount());
	}

	@Test
	void givenJoinWithDuplicateRows_whenPageWhereWithoutDistinct_thenTotalCountsEntitiesOnce() {
		assertEquals(3, carModelRepository.pageWhere(
				(cb, root) -> new PredicateAndOrder(
						root.join(CarModel_.cars).get(Car_.color).in("red", "green"),
						OrderBy.asc(root.get(CarModel_.id))),
				1,
				10).getTotalCount());
	}

	@Test
	void givenJoinWithDuplicateRows_whenPageWithoutDistinct_thenPagesAreFull() {
		PredicateBuilder<CarModel> redOrGreen = (cb, root) ->
				root.join(CarModel_.cars).get(Car_.color).in("red", "green");

		assertPages(pageNumber -> Select.from(CarModel.class, em)
				.where(redOrGreen)
				.orderBy(OrderAttr.asc(CarModel_.id))
				.page(pageNumber, 2));
		assertPages(pageNumber -> carModelRepository.pageWhere(
				(cb, root) -> new PredicateAndOrder(redOrGreen.build(cb, root), OrderBy.asc(root.get(CarModel_.id))),
				pageNumber,
				2));
	}

	@Test
	void givenOrderByToOneJoin_whenPage_thenDistinctNotApplied() {
		// H2 rejects DISTINCT when sorting by a column of a joined table.
		ResultPage<Car> page = Select.from(Car.class, em)
				.whereAndOrder((cb, root) -> new PredicateAndOrder(List.of(
						OrderBy.asc(root.join(Car_.model).get(CarModel_.name)),
						OrderBy.asc(root.get(Car_.id)))))
				.page(1, 2);
		assertEquals(List.of(6L, 4L), page.getResults().stream().map(Car::getId).collect(Collectors.toList()));
		assertEquals(6, page.getTotalCount());
	}

	@Test
	void givenDistinctFalse_whenPageWithDuplicateRows_thenDistinctNotApplied() {
		// H2 rejects DISTINCT when sorting by a column of a joined table.
		ResultPage<CarModel> page = Select.from(CarModel.class, em)
				.whereAndOrder((cb, root) -> {
					Join<CarModel, Car> car = root.join(CarModel_.cars);
					return new PredicateAndOrder(car.get(Car_.color).in("red", "green"), OrderBy.asc(car.get(Car_.id)));
				})
				.distinct(false)
				.page(1, 2);
		assertEquals(List.of(1L), modelIds(page));
		assertEquals(4, page.getTotalCount());
	}

	@Test
	void givenQueryBuilderSetsDistinct_whenDistinctFalse_thenDistinctTurnedOff() {
		QueryBuilder<CarModel> distinctQuery = (cb, root, query, omitSorting) -> {
			query.where(root.join(CarModel_.cars).get(Car_.color).in("red", "green"));
			query.orderBy(cb.asc(root.get(CarModel_.id)));
			query.distinct(true);
		};
		// The first two rows belong to the same model.
		assertEquals(1, Select.from(CarModel.class, em).where(distinctQuery).distinct(false).limit(2).list().size());
	}

	private void assertPages(IntFunction<ResultPage<CarModel>> pageLoader) {
		assertEquals(List.of(1L, 2L), modelIds(pageLoader.apply(1)));
		assertEquals(List.of(3L), modelIds(pageLoader.apply(2)));
		assertEquals(3, pageLoader.apply(1).getTotalCount());
	}

	private List<Long> modelIds(ResultPage<CarModel> page) {
		return page.getResults().stream().map(CarModel::getId).collect(Collectors.toList());
	}

	private void rollback(Runnable runnable) {
		em.getTransaction().begin();
		try {
			runnable.run();
		} finally {
			em.getTransaction().rollback();
		}
	}
}
