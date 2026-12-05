
package com.devtrack.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ReleaseConcurrencyIntegrationTest {

    private static final long PROJECT_ID = 1L;
    private static final long MANAGER_ID = 2L;
    private static final long DEFECT_ID = 312L;

    private static final String CONSTRAINT_VIOLATION = "23514";

    @Autowired
    private DataSource dataSource;

    private Long testReleaseId;

    private enum Action {
        INSERT_LINK,
        DELETE_LINK,
        FINALIZE_RELEASE
    }

    private record MutationResult(
            String sqlState,
            int affectedRows) {
    }

    // ==========================================
    // TEMPORARY COMMITTED FIXTURE
    // ==========================================

    @BeforeEach
    void createTestRelease() throws Exception {

        String versionLabel = "race-" + UUID.randomUUID();

        try (
                Connection connection = dataSource.getConnection();

                PreparedStatement statement = connection.prepareStatement(
                        """
                                INSERT INTO project_releases (
                                    project_id,
                                    created_by_id,
                                    name,
                                    version_label,
                                    status
                                )
                                VALUES (
                                    ?, ?, ?, ?, 'DRAFT'
                                )
                                RETURNING id
                                """)) {

            statement.setLong(1, PROJECT_ID);
            statement.setLong(2, MANAGER_ID);

            statement.setString(
                    3,
                    "Step 133 Concurrency Test");

            statement.setString(4, versionLabel);

            try (
                    ResultSet result = statement.executeQuery()) {

                assertTrue(result.next());

                testReleaseId = result.getLong(1);
            }
        }
    }

    // ==========================================
    // CLEAN UP TEMPORARY FIXTURE
    // ==========================================

    @AfterEach
    void cleanUp() throws Exception {

        if (testReleaseId == null) {
            return;
        }

        try (
                Connection connection = dataSource.getConnection()) {

            connection.setAutoCommit(false);

            try {

                // Restore only the temporary test
                // release to an editable status.

                executeSingleIdUpdate(
                        connection,
                        """
                                UPDATE project_releases
                                SET status = 'DRAFT',
                                    released_at = NULL
                                WHERE id = ?
                                  AND version_label LIKE 'race-%'
                                """,
                        testReleaseId);

                // V7 permits association removal
                // after the temporary release
                // has been restored to DRAFT.

                executeSingleIdUpdate(
                        connection,
                        """
                                DELETE FROM release_defects
                                WHERE release_id = ?
                                """,
                        testReleaseId);

                executeSingleIdUpdate(
                        connection,
                        """
                                DELETE FROM project_releases
                                WHERE id = ?
                                  AND version_label LIKE 'race-%'
                                """,
                        testReleaseId);

                connection.commit();

            } catch (Exception exception) {

                connection.rollback();
                throw exception;
            }
        }
    }

    // ==========================================
    // JDBC HELPERS
    // ==========================================

    private int executeSingleIdUpdate(
            Connection connection,
            String sql,
            long id) throws SQLException {

        try (
                PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            return statement.executeUpdate();
        }
    }

    private void beginTransaction(
            Connection connection) throws SQLException {

        connection.setTransactionIsolation(
                Connection.TRANSACTION_READ_COMMITTED);

        connection.setAutoCommit(false);

        try (
                Statement statement = connection.createStatement()) {

            statement.execute(
                    "SET LOCAL lock_timeout = '12s'");
        }
    }

    private int backendPid(
            Connection connection) throws SQLException {

        try (
                Statement statement = connection.createStatement();

                ResultSet result = statement.executeQuery(
                        "SELECT pg_backend_pid()")) {

            assertTrue(result.next());

            return result.getInt(1);
        }
    }

    // ==========================================
    // SQL ACTIONS
    // ==========================================

    private int executeAction(
            Connection connection,
            Action action) throws SQLException {

        switch (action) {

            case INSERT_LINK -> {

                try (
                        PreparedStatement statement = connection.prepareStatement(
                                """
                                        INSERT INTO release_defects (
                                            release_id,
                                            defect_id,
                                            linked_by_id
                                        )
                                        VALUES (?, ?, ?)
                                        """)) {

                    statement.setLong(
                            1,
                            testReleaseId);

                    statement.setLong(
                            2,
                            DEFECT_ID);

                    statement.setLong(
                            3,
                            MANAGER_ID);

                    return statement.executeUpdate();
                }
            }

            case DELETE_LINK -> {

                try (
                        PreparedStatement statement = connection.prepareStatement(
                                """
                                        DELETE FROM release_defects
                                        WHERE release_id = ?
                                          AND defect_id = ?
                                        """)) {

                    statement.setLong(
                            1,
                            testReleaseId);

                    statement.setLong(
                            2,
                            DEFECT_ID);

                    return statement.executeUpdate();
                }
            }

            case FINALIZE_RELEASE -> {

                return executeSingleIdUpdate(
                        connection,
                        """
                                UPDATE project_releases
                                SET status = 'RELEASED',
                                    released_at = CURRENT_TIMESTAMP,
                                    updated_at = CURRENT_TIMESTAMP,
                                    version = version + 1
                                WHERE id = ?
                                """,
                        testReleaseId);
            }
        }

        throw new IllegalArgumentException(
                "Unknown database action");
    }

    // ==========================================
    // INDEPENDENT WORKER TRANSACTION
    // ==========================================

    private MutationResult runWorker(
            Action action,
            CompletableFuture<Integer> workerPid) throws Exception {

        try (
                Connection connection = dataSource.getConnection()) {

            beginTransaction(connection);

            workerPid.complete(
                    backendPid(connection));

            try {

                int affectedRows = executeAction(
                        connection,
                        action);

                connection.commit();

                return new MutationResult(
                        null,
                        affectedRows);

            } catch (SQLException exception) {

                connection.rollback();

                return new MutationResult(
                        exception.getSQLState(),
                        0);
            }

        } catch (Exception exception) {

            workerPid.completeExceptionally(
                    exception);

            throw exception;
        }
    }

    // ==========================================
    // OBSERVE POSTGRESQL ROW LOCKING
    // ==========================================

    private void assertBlockedBy(
            int waitingPid,
            int blockingPid) throws Exception {

        long deadline = System.nanoTime() +
                TimeUnit.SECONDS.toNanos(6);

        boolean blocked = false;

        try (
                Connection inspector = dataSource.getConnection();

                PreparedStatement statement = inspector.prepareStatement(
                        """
                                SELECT ? = ANY(
                                    pg_blocking_pids(?)
                                )
                                """)) {

            statement.setInt(1, blockingPid);
            statement.setInt(2, waitingPid);

            while (System.nanoTime() < deadline) {

                try (
                        ResultSet result = statement.executeQuery()) {

                    assertTrue(result.next());

                    if (result.getBoolean(1)) {

                        blocked = true;
                        break;
                    }
                }

                Thread.sleep(40);
            }
        }

        assertTrue(
                blocked,
                "Expected PostgreSQL session "
                        + waitingPid
                        + " to wait for session "
                        + blockingPid);
    }

    // ==========================================
    // COMMITTED ASSOCIATION FIXTURE
    // ==========================================

    private void createCommittedAssociation()
            throws Exception {

        try (
                Connection connection = dataSource.getConnection()) {

            assertEquals(
                    1,
                    executeAction(
                            connection,
                            Action.INSERT_LINK));
        }
    }

    // ==========================================
    // TEST 1 — FINALIZATION WINS, LINK FAILS
    // ==========================================

    @Test
    void finalizationBlocksConcurrentDefectLink()
            throws Exception {

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try (
                Connection finalizer = dataSource.getConnection()) {

            beginTransaction(finalizer);

            int blockingPid = backendPid(finalizer);

            // A release with no linked defects
            // may be finalized.

            assertEquals(
                    1,
                    executeAction(
                            finalizer,
                            Action.FINALIZE_RELEASE));

            CompletableFuture<Integer> workerPid = new CompletableFuture<>();

            Future<MutationResult> worker = executor.submit(
                    () -> runWorker(
                            Action.INSERT_LINK,
                            workerPid));

            assertBlockedBy(
                    workerPid.get(
                            5,
                            TimeUnit.SECONDS),
                    blockingPid);

            finalizer.commit();

            MutationResult result = worker.get(
                    15,
                    TimeUnit.SECONDS);

            assertEquals(
                    CONSTRAINT_VIOLATION,
                    result.sqlState());

        } finally {

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            15,
                            TimeUnit.SECONDS));
        }

        assertEquals(
                "RELEASED",
                currentReleaseStatus());

        assertEquals(
                0L,
                countTestAssociations());
    }

    // ==========================================
    // TEST 2 — UNLINK WINS, FINALIZATION SUCCEEDS
    // ==========================================

    @Test
    void unlinkFirstMakesFinalizationWait()
            throws Exception {

        // Defect #312 is IN_PROGRESS.
        // Removing the link makes the release
        // eligible for finalization.

        createCommittedAssociation();

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try (
                Connection unlinker = dataSource.getConnection()) {

            beginTransaction(unlinker);

            int blockingPid = backendPid(unlinker);

            assertEquals(
                    1,
                    executeAction(
                            unlinker,
                            Action.DELETE_LINK));

            CompletableFuture<Integer> workerPid = new CompletableFuture<>();

            Future<MutationResult> worker = executor.submit(
                    () -> runWorker(
                            Action.FINALIZE_RELEASE,
                            workerPid));

            assertBlockedBy(
                    workerPid.get(
                            5,
                            TimeUnit.SECONDS),
                    blockingPid);

            unlinker.commit();

            MutationResult result = worker.get(
                    15,
                    TimeUnit.SECONDS);

            assertNull(result.sqlState());

            assertEquals(
                    1,
                    result.affectedRows());

        } finally {

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            15,
                            TimeUnit.SECONDS));
        }

        assertEquals(
                "RELEASED",
                currentReleaseStatus());

        assertEquals(
                0L,
                countTestAssociations());
    }

    // ==========================================
    // TEST 3 — LINK WINS, READINESS GATE REJECTS
    // ==========================================

    @Test
    void linkingUnreadyDefectBlocksFinalization()
            throws Exception {

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try (
                Connection linker = dataSource.getConnection()) {

            beginTransaction(linker);

            int blockingPid = backendPid(linker);

            // Link Defect #312, but do not commit.
            // The V7 trigger holds a release lock.

            assertEquals(
                    1,
                    executeAction(
                            linker,
                            Action.INSERT_LINK));

            CompletableFuture<Integer> workerPid = new CompletableFuture<>();

            Future<MutationResult> worker = executor.submit(
                    () -> runWorker(
                            Action.FINALIZE_RELEASE,
                            workerPid));

            assertBlockedBy(
                    workerPid.get(
                            5,
                            TimeUnit.SECONDS),
                    blockingPid);

            // Once this commits, the finalizer
            // must see the linked IN_PROGRESS defect.

            linker.commit();

            MutationResult result = worker.get(
                    15,
                    TimeUnit.SECONDS);

            assertEquals(
                    CONSTRAINT_VIOLATION,
                    result.sqlState());

        } finally {

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            15,
                            TimeUnit.SECONDS));
        }

        assertEquals(
                "DRAFT",
                currentReleaseStatus());

        assertEquals(
                1L,
                countTestAssociations());
    }

    // ==========================================
    // QUERY HELPERS
    // ==========================================

    private String currentReleaseStatus()
            throws SQLException {

        try (
                Connection connection = dataSource.getConnection();

                PreparedStatement statement = connection.prepareStatement(
                        """
                                SELECT status
                                FROM project_releases
                                WHERE id = ?
                                """)) {

            statement.setLong(
                    1,
                    testReleaseId);

            try (
                    ResultSet result = statement.executeQuery()) {

                assertTrue(result.next());

                return result.getString(1);
            }
        }
    }

    private long countTestAssociations()
            throws SQLException {

        try (
                Connection connection = dataSource.getConnection();

                PreparedStatement statement = connection.prepareStatement(
                        """
                                SELECT COUNT(*)
                                FROM release_defects
                                WHERE release_id = ?
                                """)) {

            statement.setLong(
                    1,
                    testReleaseId);

            try (
                    ResultSet result = statement.executeQuery()) {

                assertTrue(result.next());

                return result.getLong(1);
            }
        }
    }
}
