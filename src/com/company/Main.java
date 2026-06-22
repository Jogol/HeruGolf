package com.company;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static com.company.HeruGolfUtil.getBoardStateCopy;
import static com.company.HeruGolfUtil.printSavableBoardToFile;

public class Main {

    static DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    static Logger log = LogManager.getLogger(Main.class);

    public static void main(String[] args) {

        final long startTime = System.nanoTime();
        int lapMinutes = 1;
        int keepSize = 50;
        int minimumScore = 20;
        int width = 8;
        int height = 8;

        if (args.length == 2) {
            lapMinutes = Integer.parseInt(args[0]);
            keepSize = Integer.parseInt(args[1]);
        }

        int attempts = 6000000 * lapMinutes * 30;
        final int finalKeepSize = keepSize;
        final int finalMinBalls = Math.max(1, width * height / 12);
        int numThreads = Runtime.getRuntime().availableProcessors();
        int solvedPuzzles = 0;
        int lap = 0;

        log.info("Using " + numThreads + " threads, " + attempts + " total attempts per lap");

        while (true) {
            long lapStartTime = System.nanoTime();
            lap++;
            log.info("Starting lap " + lap + " at " + LocalDateTime.now() + ", runtime: " + formatTime(System.nanoTime() - startTime));

            AtomicInteger lapSolved = new AtomicInteger(0);
            AtomicInteger unsolvable = new AtomicInteger(0);
            AtomicInteger totalProcessed = new AtomicInteger(0);

            ExecutorService executor = Executors.newFixedThreadPool(numThreads);
            List<Future<List<Puzzle>>> futures = new ArrayList<>();
            int attemptsPerThread = attempts / numThreads;

            ScheduledExecutorService reporter = Executors.newSingleThreadScheduledExecutor();
            reporter.scheduleAtFixedRate(() -> {
                int processed = totalProcessed.get();
                if (processed == 0) return;
                long elapsed = System.nanoTime() - lapStartTime;
                long eta = (long) ((double) elapsed / processed * attempts) - elapsed;
                int pct = Math.min(100, (int) (100.0 * processed / attempts));
                log.info(pct + "% - Elapsed: " + formatTime(elapsed) + " - ETA: " + formatTime(eta)
                        + " - Found: " + lapSolved.get());
            }, 5, 5, TimeUnit.SECONDS);

            for (int t = 0; t < numThreads; t++) {
                futures.add(executor.submit(() -> {
                    List<Puzzle> local = new ArrayList<>();
                    int batchCount = 0;
                    for (int i = 0; i < attemptsPerThread; i++) {
                        HeruGolfGenerator golfGenerator = new HeruGolfGenerator(width, height);
                        if (countBalls(golfGenerator.getBoardState()) < finalMinBalls) continue;
                        HeruGolfSolver golfSolver = new HeruGolfSolver(
                                getBoardStateCopy(golfGenerator.getBoardState()),
                                getBoardStateCopy(golfGenerator.getBallNumbers()));
                        if (golfSolver.getSolved()) {
                            lapSolved.incrementAndGet();
                            if (golfSolver.getScore() > minimumScore) {
                                local.add(new Puzzle(golfGenerator.boardState, golfGenerator.ballNumbers, golfSolver.getScore()));
                            }
                        } else {
                            unsolvable.incrementAndGet();
                        }
                        if (local.size() > finalKeepSize * 100) {
                            trimList(local, finalKeepSize);
                        }
                        if (++batchCount == 1000) {
                            totalProcessed.addAndGet(1000);
                            batchCount = 0;
                        }
                    }
                    totalProcessed.addAndGet(batchCount);
                    return local;
                }));
            }

            List<Puzzle> puzzleToplist = new ArrayList<>();
            for (Future<List<Puzzle>> f : futures) {
                try {
                    puzzleToplist.addAll(f.get());
                } catch (InterruptedException | ExecutionException e) {
                    log.error("Thread error", e);
                }
            }
            reporter.shutdown();
            executor.shutdown();

            solvedPuzzles += lapSolved.get();

            if (puzzleToplist.size() > keepSize) {
                trimList(puzzleToplist, keepSize);
            }

            if (puzzleToplist.isEmpty()) {
                log.info("No boards created this run.");
            }

            String timeStamp = LocalDateTime.now().format(formatter);
            for (int i = 0; i < puzzleToplist.size(); i++) {
                Puzzle puzzle = puzzleToplist.get(i);
                String puzzleName = width + "x" + height + "_" + puzzle.getScore() + "_" + (i + 1) + "_" + timeStamp;
                printSavableBoardToFile(puzzleName, puzzle.getBoardState(), puzzle.getBallState());
            }

            int highestScore = puzzleToplist.isEmpty() ? 0 : puzzleToplist.get(0).getScore();
            log.info("Solved: " + solvedPuzzles + ", Highest score: " + highestScore + ", Unsolvable: " + unsolvable.get() + "/" + attempts);
            log.info("Toplist size: " + puzzleToplist.size());
            log.info("Lap time: " + formatTime(System.nanoTime() - lapStartTime));
            log.info("Total time: " + formatTime(System.nanoTime() - startTime));
            break;
        }
    }

    private static String formatTime(long nanos) {
        return String.format("%02d:%02d:%02d",
                TimeUnit.NANOSECONDS.toHours(nanos),
                TimeUnit.NANOSECONDS.toMinutes(nanos) - TimeUnit.HOURS.toMinutes(TimeUnit.NANOSECONDS.toHours(nanos)),
                TimeUnit.NANOSECONDS.toSeconds(nanos) - TimeUnit.MINUTES.toSeconds(TimeUnit.NANOSECONDS.toMinutes(nanos)));
    }

    private static int countBalls(int[][] board) {
        int count = 0;
        for (int[] col : board)
            for (int tile : col)
                if (tile == HeruGolfUtil.TileState.BALL.getValue()) count++;
        return count;
    }

    private static void trimList(List<?> list, int newLength) {
        Collections.sort(list, Collections.reverseOrder());
        list.subList(newLength, list.size()).clear();
    }

    public static void testDistribution() {
        ArrayList<Integer> test = new ArrayList<>();
        HeruGolfGenerator golfGenerator = new HeruGolfGenerator(10, 10);
        for (int i = 0; i < 10000; i++) {
            test.add(golfGenerator.generateNextBall());
        }
        HashMap<Integer, Integer> results = new HashMap<>();
        for (int integer : test) {
            if (results.get(integer) != null) {
                results.put(integer, results.get(integer) + 1);
            } else {
                results.put(integer, 1);
            }
        }

        for (int i = 1; i < 10; i++) {
            System.out.print(i + "\t");
        }
        System.out.println();
        for (int i = 1; i < 10; i++) {
            System.out.print(results.getOrDefault(i, 0) + "\t");
        }
        System.out.println();
    }

    private static void printGaussianAveragesEtc() {
        ArrayList<ArrayList<Double>> results = new ArrayList<>(8);
        for (int i = 0; i < 8; i++) {
            results.add(new ArrayList<>());
        }

        for (int i = 0; i < 1000; i++) {
            double res = getGaussian(2.5, 1);
            int resInt = (int) res;
            results.get(resInt).add(res);
        }

        OptionalDouble[] averages = new OptionalDouble[8];
        for (int i = 0; i < results.size(); i++) {
            averages[i] = results.get(i).stream().mapToDouble(a -> a).average();
        }

        for (ArrayList<Double> result : results) {
            System.out.print(result.size() + " ");
        }
        System.out.println();
        for (OptionalDouble result : averages) {
            result.ifPresent(System.out::println);
        }
    }

    private static double getGaussian(double aMean, double aVariance) {
        Random fRandom = new Random();
        return aMean + fRandom.nextGaussian() * aVariance;
    }
}
