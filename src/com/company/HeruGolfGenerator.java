package com.company;

import java.io.*;
import java.util.*;

import static com.company.HeruGolfUtil.*;


public class HeruGolfGenerator {

    int width;
    int height;
    float waterRatio = 0.2f;
    float fillRatio = 0.65f;
    float basePropagation = 1f;
    int maxAttempts = 50;
    int[][] boardState;
    int[][] ballNumbers;
    int[] values = new int[]{1, 2, 3, 7, 9, 11, 13};
    int filledTileCount = 0;
    Random rand;

    HeruGolfGenerator(int width, int height) {
        this.width = width;
        this.height = height;
        rand = new Random();
        boardState = new int[width][height];
        ballNumbers = new int[width][height];

        generateWaterHazards();
        //boardState = readBoardStateFromFile("C:\\Users\\Jonat\\Dev\\IdeaProjects\\HeruGolf\\src\\ManualWater\\symmetricWater.txt");
        generateBallsAndHoles();

        removeSolution();
    }

    private void removeSolution() {
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                int tile = boardState[i][j];
                if (tile == TileState.HORIZONTAL.getValue() ||
                        tile == TileState.VERTICAL.getValue() ||
                        tile == TileState.ATTEMPT.getValue()) {
                    setBoardTile(i, j, TileState.EMPTY.getValue());
                } else if (tile == TileState.WATER_PLUS_HORIZONTAL.getValue() || tile == TileState.WATER_PLUS_VERTICAL.getValue()) {
                    setBoardTile(i, j, TileState.WATER.getValue());
                }
            }
        }
    }

    private void generateBallsAndHoles() {
        float fullness = getBoardFullness();
        int attempts = 0;
        while (fullness < fillRatio) {
            int ballSize = generateNextBall();
            if (!placeLine(ballSize, null)) {
                attempts++;
                if (attempts >= maxAttempts) {
                    break;
                }
            }
            fullness = getBoardFullness();
        }
    }

    private boolean placeLine(int lineLength, Position startPosition) {
        if (lineLength == 0) {
            setBoardTile(startPosition.getX(), startPosition.getY(), TileState.HOLE.getValue());
            return true;
        }
        int[][] attemptedTiles = getBoardStateCopy(boardState);
        boolean done = false;
        boolean startPosProvided = startPosition != null;

        while (!done) {
            if (startPosProvided) {
                done = true;
            } else {
                startPosition = getRandomOpenPosition(attemptedTiles);
                if (startPosition == null) {
                    return false;
                }
                attemptedTiles[startPosition.getX()][startPosition.getY()] = TileState.ATTEMPT.getValue();
            }

            Direction[] directions = {Direction.UP, Direction.RIGHT, Direction.DOWN, Direction.LEFT};
            for (int d = 3; d > 0; d--) {
                int s = rand.nextInt(d + 1);
                Direction tmp = directions[d]; directions[d] = directions[s]; directions[s] = tmp;
            }

            for (Direction direction : directions) {
                Position currentPosition = startPosition;
                ArrayList<Position> positionHistory = new ArrayList<>();
                Position lineStartPosition = currentPosition;
                for (int i = 0; i < lineLength; i++) {
                    Position nextPosition = nextPositionInDirection(currentPosition, direction);
                    boolean isLastPosition = lineLength - 1 == i;
                    if (isInsideBounds(nextPosition) && isAValidPath(nextPosition, isLastPosition)) {
                        positionHistory.add(nextPosition);
                        currentPosition = nextPosition;
                    } else {
                        break;
                    }
                }
                if (positionHistory.size() == lineLength) {
                    if (!startPosProvided) {
                        setBoardTile(lineStartPosition.getX(), lineStartPosition.getY(), TileState.BALL.getValue());
                        ballNumbers[lineStartPosition.getX()][lineStartPosition.getY()] = lineLength;
                    }
                    for (Position position : positionHistory) {
                        if (direction == Direction.UP || direction == Direction.DOWN) {
                            if (boardState[position.getX()][position.getY()] == TileState.WATER.getValue()) {
                                setBoardTile(position.getX(), position.getY(), TileState.WATER_PLUS_VERTICAL.getValue());
                            } else {
                                setBoardTile(position.getX(), position.getY(), TileState.VERTICAL.getValue());
                            }
                        } else if (direction == Direction.RIGHT || direction == Direction.LEFT) {
                            if (boardState[position.getX()][position.getY()] == TileState.WATER.getValue()) {
                                setBoardTile(position.getX(), position.getY(), TileState.WATER_PLUS_HORIZONTAL.getValue());
                            } else {
                                setBoardTile(position.getX(), position.getY(), TileState.HORIZONTAL.getValue());
                            }
                        }
                    }
                    float fullness = getBoardFullness();
                    float propagationChance = basePropagation - (fullness / 10);
                    Position lastPosition = positionHistory.get(positionHistory.size() - 1);
                    if (rand.nextFloat() < propagationChance) {
                        if (!placeLine(lineLength - 1, lastPosition)) {
                            setBoardTile(lastPosition.getX(), lastPosition.getY(), TileState.HOLE.getValue());
                        }
                    } else {
                        setBoardTile(lastPosition.getX(), lastPosition.getY(), TileState.HOLE.getValue());
                    }
                    return true;
                }
            }
        }

        return false;
    }

    private boolean isAValidPath(Position nextPosition, boolean isLastPosition) {
        boolean isEmpty = boardState[nextPosition.getX()][nextPosition.getY()] == TileState.EMPTY.getValue();
        boolean isWater = boardState[nextPosition.getX()][nextPosition.getY()] == TileState.WATER.getValue();
        return (isEmpty || (isWater && !isLastPosition));
    }

    private boolean isInsideBounds(Position position) {
        return position != null && position.getX() >= 0 && position.getX() < width && position.getY() >= 0 && position.getY() < height;
    }

    private Position getRandomOpenPosition(int[][] attemptedTiles) {
        if (!boardHasEmptyTile(attemptedTiles)) {
            return null;
        }
        int x, y;
        do {
            x = rand.nextInt(width);
            y = rand.nextInt(height);
        } while (attemptedTiles[x][y] != TileState.EMPTY.getValue());
        return new Position(x, y);
    }

    private boolean boardHasEmptyTile(int[][] board) {
        for (int i = 0; i < board.length; i++) {
            for (int j = 0; j < board[0].length; j++) {
                if (board[i][j] == TileState.EMPTY.getValue()) {
                    return true;
                }
            }
        }
        return false;
    }

    private float getBoardFullness() {
        return (float) filledTileCount / (width * height);
    }

    private void setBoardTile(int x, int y, int value) {
        int old = boardState[x][y];
        if (old == 0 && value != 0) filledTileCount++;
        else if (old != 0 && value == 0) filledTileCount--;
        boardState[x][y] = value;
    }

    private int[] generateBallsAmount() {
        int maxBallSize = 7;
        ArrayList<ArrayList<Double>> results = new ArrayList<>(maxBallSize);
        for (int i = 0; i < maxBallSize; i++) {
            results.add(new ArrayList<>());
        }
        double mean = Math.max((double) width, height) / 2;
        double variance = mean / 3;

        for (int i = 0; i < 1000; i++) {
            double res = getGaussian(mean, variance);
            int resInt = (int) res;

            if (resInt >= 0 && resInt < results.size()) {
                results.get(resInt).add(res);
            }

            int tilesUsed = estimateTilesUsed(results);
            if (tilesUsed > (width * height * fillRatio)) {
                int[] ballsAmounts = new int[maxBallSize];
                for (int j = 0; j < results.size(); j++) {
                    ballsAmounts[j] = results.get(j).size();
                }
                return ballsAmounts;
            }
        }

        return null;
    }

    public int generateNextBall() {
        int intResult = 0;
        int min = 1;
        int max = (int) (Math.max(width, height) * 0.8);
        double mean = Math.max((double) width, height) / 2;
        double variance = mean / 6;
        while (intResult < min || intResult > max) {
            double result = getGaussian(mean, variance);
            intResult = (int) result + 1;
        }
        return intResult;
    }

    private int estimateTilesUsed(ArrayList<ArrayList<Double>> results) {
        int tilesUsed = 0;
        for (int i = 0; i < results.size(); i++) {
            tilesUsed += results.get(i).size() * values[i];
        }
        return tilesUsed;
    }

    private void printPlayableBoard(int[][] board) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int tile = board[x][y];
                String substString;
                switch (tile) {
                    case 0 -> substString = " ";
                    case 1 -> substString = "-";
                    case 2 -> substString = "|";
                    case 3 -> substString = "X";
                    case 4 -> substString = ballNumbers[x][y] + "";
                    case 5 -> substString = "H";
                    default -> substString = "ERROR";
                }
                System.out.print(substString + " ");
            }
            System.out.println();
        }
    }

    private void generateWaterHazards() {
        int waterBlockCount = Math.round(width * height * waterRatio);
        for (int i = 0; i < waterBlockCount; i++) {
            setBoardTile(rand.nextInt(width), rand.nextInt(height), TileState.WATER.getValue());
        }
    }

    private int[][] readBoardStateFromFile(String fileName) {
        ArrayList<String[]> data = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(new File(fileName)))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] lineItems = line.split("\t");
                data.add(lineItems);
            }
            int[][] matrix = new int[data.get(0).length][data.size()];
            for (int i = 0; i < matrix[0].length; i++) {
                for (int j = 0; j < matrix.length; j++) {
                    matrix[j][i] = Integer.parseInt(data.get(i)[j]);
                }
            }
            return matrix;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private double getGaussian(double aMean, double aVariance) {
        return aMean + rand.nextGaussian() * aVariance;
    }

    public int[][] getBoardState() {
        return boardState;
    }

    public int[][] getBallNumbers() {
        return ballNumbers;
    }
}
