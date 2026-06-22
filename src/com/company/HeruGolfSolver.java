package com.company;

import java.util.*;

import static com.company.HeruGolfUtil.*;

public class HeruGolfSolver {

    int[][] boardState;
    int[][] ballNumbers;
    int[][] solvedNumbers;
    HashMap<Position, Position> possibleHoleBallPairs;
    HashMap<Position, Position> ballSource;
    HashMap<Position, Integer> ballsForHoleCounter;
    int width;
    int height;
    int occurrencesOfMultiplePossibilites = 0;
    int score = 0;
    boolean solved = false;
    boolean tryGuessingFlag = false;

    // long bitmask tempMoves requires width*height <= 64
    private static final Direction[] DIRECTIONS = {Direction.UP, Direction.RIGHT, Direction.DOWN, Direction.LEFT};

    HeruGolfSolver(int[][] boardState, int[][] ballNumbers) {
        this.boardState = boardState;
        this.ballNumbers = ballNumbers;

        width = boardState.length;
        height = boardState[0].length;

        if (width * height > 64) throw new IllegalArgumentException("Board too large for bitmask solver: " + width + "x" + height);

        solvedNumbers = new int[width][height];
        ballSource = new HashMap<>();

        while (!isSolved()) {
            possibleHoleBallPairs = new HashMap<>();
            ballsForHoleCounter = new HashMap<>();
            if (findProgressFromBall()) {
                // ball progress
            } else if (findProgressFromHole()) {
                // hole progress
            } else {
                return;
            }
        }

        solved = true;
    }

    public int getOccurrencesOfMultiplePossibilites() {
        return occurrencesOfMultiplePossibilites;
    }

    public int getScore() {
        return score;
    }

    public boolean getSolved() {
        return solved;
    }

    private boolean findProgressFromBall() {
        score++;

        for (int i = 0; i < boardState.length; i++) {
            for (int j = 0; j < boardState[0].length; j++) {
                if (boardState[i][j] == TileState.BALL.getValue() && solvedNumbers[i][j] == 0) {
                    int lineLength = ballNumbers[i][j];
                    if (lineLength == 0) continue; // error state from incorrect solver deduction; let solver fail gracefully

                    Position currentPosition = new Position(i, j);
                    HashMap<Direction, ArrayList<Position>> traversableLines = getTraversableLines(currentPosition, lineLength);
                    HashMap<Direction, ArrayList<Position>> endingInHoleLines;
                    if (traversableLines.keySet().size() == 1) {
                        endingInHoleLines = traversableLines;
                    } else {
                        endingInHoleLines = keepLinesEndingInAHole(currentPosition, traversableLines, lineLength);
                    }

                    if (endingInHoleLines.keySet().size() == 1) {
                        score -= 5;
                        Direction solutionDirection = endingInHoleLines.keySet().iterator().next();
                        ArrayList<Position> solutionLine = endingInHoleLines.get(solutionDirection);

                        for (int k = 0; k < solutionLine.size() - 1; k++) {
                            Position position = solutionLine.get(k);
                            if (solutionDirection == Direction.UP || solutionDirection == Direction.DOWN) {
                                boardState[position.getX()][position.getY()] = TileState.VERTICAL.getValue();
                            } else if (solutionDirection == Direction.RIGHT || solutionDirection == Direction.LEFT) {
                                boardState[position.getX()][position.getY()] = TileState.HORIZONTAL.getValue();
                            }
                        }

                        Position lastPosition = solutionLine.get(solutionLine.size() - 1);
                        if (!(boardState[lastPosition.getX()][lastPosition.getY()] == TileState.HOLE.getValue())) {
                            boardState[lastPosition.getX()][lastPosition.getY()] = TileState.BALL.getValue();
                            ballNumbers[lastPosition.getX()][lastPosition.getY()] = lineLength - 1;
                            ballSource.put(lastPosition, currentPosition);
                        } else {
                            solvedNumbers[lastPosition.getX()][lastPosition.getY()] = 1;
                            score -= 10;
                        }
                        solvedNumbers[i][j] = 1;
                        return true;
                    } else {
                        occurrencesOfMultiplePossibilites++;
                    }
                }
            }
        }

        return false;
    }

    private HashMap<Direction, ArrayList<Position>> getTraversableLines(Position startPosition, int lineLength) {
        HashMap<Direction, ArrayList<Position>> possibleLines = new HashMap<>();

        for (Direction direction : DIRECTIONS) {
            ArrayList<Position> positionHistory = new ArrayList<>();
            Position currentPosition = startPosition;
            for (int k = 0; k < lineLength; k++) {
                Position nextPosition = nextPositionInDirection(currentPosition, direction);
                if (isInsideBounds(nextPosition)) {
                    boolean isLastPosition = lineLength - 1 == k;
                    if (isValidPositionForPath(nextPosition, isLastPosition) || (isLastPosition && positionIsUnusedHole(nextPosition))) {
                        positionHistory.add(nextPosition);
                        currentPosition = nextPosition;
                    } else {
                        break;
                    }
                } else {
                    break;
                }
            }
            if (positionHistory.size() == lineLength) {
                possibleLines.put(direction, positionHistory);
            }
        }
        return possibleLines;
    }

    private HashMap<Direction, ArrayList<Position>> keepLinesEndingInAHole(Position originalPos, HashMap<Direction, ArrayList<Position>> traversableLines, int lineLength) {
        HashMap<Direction, ArrayList<Position>> filteredLines = new HashMap<>();
        for (Direction solutionDirection : traversableLines.keySet()) {
            ArrayList<Position> solutionLine = traversableLines.get(solutionDirection);
            if (solutionLine.isEmpty()) continue;
            Position lastPosition = solutionLine.get(solutionLine.size() - 1);

            long tempMoves = 0L;
            for (int k = 0; k < solutionLine.size() - 1; k++) {
                Position position = solutionLine.get(k);
                tempMoves |= 1L << (position.getX() * height + position.getY());
            }

            if (isSolveableBranch(originalPos, lastPosition, tempMoves, lineLength - 1)) {
                filteredLines.put(solutionDirection, traversableLines.get(solutionDirection));
                score += 5;
            }
        }
        return filteredLines;
    }

    private boolean isSolveableBranch(Position originalPosition, Position startPosition, long tempMoves, int lineLength) {
        if (boardState[startPosition.getX()][startPosition.getY()] == TileState.HOLE.getValue()) {
            possibleHoleBallPairs.put(startPosition, originalPosition);
            ballsForHoleCounter.merge(startPosition, 1, Integer::sum);
            return true;
        } else if (lineLength == 0) {
            return false;
        }

        HashMap<Direction, ArrayList<Position>> possibleLines = new HashMap<>();
        for (Direction direction : DIRECTIONS) {
            ArrayList<Position> positionHistory = new ArrayList<>();
            Position currentPosition = startPosition;
            for (int k = 0; k < lineLength; k++) {
                Position nextPosition = nextPositionInDirection(currentPosition, direction);
                if (isInsideBounds(nextPosition) && (tempMoves >> (nextPosition.getX() * height + nextPosition.getY()) & 1L) == 0) {
                    boolean isLastPosition = lineLength - 1 == k;
                    if (isValidPositionForPath(nextPosition, isLastPosition) || (isLastPosition && positionIsUnusedHole(nextPosition))) {
                        positionHistory.add(nextPosition);
                        currentPosition = nextPosition;
                    } else {
                        break;
                    }
                } else {
                    break;
                }
            }
            if (positionHistory.size() == lineLength) {
                possibleLines.put(direction, positionHistory);
            }
        }

        if (possibleLines.isEmpty()) {
            return false;
        }

        boolean isSolveable = false;
        for (Direction solutionDirection : possibleLines.keySet()) {
            ArrayList<Position> solutionLine = possibleLines.get(solutionDirection);
            Position lastPosition = solutionLine.get(solutionLine.size() - 1);

            for (int k = 0; k < solutionLine.size() - 1; k++) {
                Position position = solutionLine.get(k);
                tempMoves |= 1L << (position.getX() * height + position.getY());
            }

            if (isSolveableBranch(originalPosition, lastPosition, tempMoves, lineLength - 1)) {
                isSolveable = true;
            }
        }

        return isSolveable;
    }

    private boolean findProgressFromHole() {
        score += 100;
        for (Position hole : ballsForHoleCounter.keySet()) {
            if (ballsForHoleCounter.get(hole) == 1) {
                Position ballPos = possibleHoleBallPairs.get(hole);
                do {
                    if (boardState[ballPos.getX()][ballPos.getY()] == TileState.BALL.getValue()) {
                        if (makeProgress(ballPos, hole)) {
                            return true;
                        }
                    } else {
                        Position nextPos = ballSource.get(ballPos);
                        if (nextPos == null) {
                            if (makeProgress(ballPos, hole)) {
                                return true;
                            }
                        } else {
                            ballPos = nextPos;
                        }
                    }
                } while (true);
            }
        }
        return false;
    }

    private boolean makeProgress(Position startPos, Position goalHole) {
        int lineLength = ballNumbers[startPos.getX()][startPos.getY()];
        return isCorrectBranch(startPos, goalHole, lineLength, 0L);
    }

    private boolean isCorrectBranch(Position currentPos, Position goalHole, int lineLength, long tempMoves) {
        if (currentPos.equals(goalHole)) {
            return true;
        } else if (lineLength == 0 || boardState[currentPos.getX()][currentPos.getY()] == TileState.HOLE.getValue()) {
            return false;
        }

        HashMap<Direction, ArrayList<Position>> traversableLines = getTraversableLines(currentPos, lineLength);
        for (Direction direction : traversableLines.keySet()) {
            ArrayList<Position> solutionLine = traversableLines.get(direction);
            Position firstStep = solutionLine.get(0);
            if ((tempMoves >> (firstStep.getX() * height + firstStep.getY()) & 1L) == 1L) {
                continue;
            }
            Position lastPos = solutionLine.get(solutionLine.size() - 1);

            for (int k = 0; k < solutionLine.size() - 1; k++) {
                Position stepPos = solutionLine.get(k);
                tempMoves |= 1L << (stepPos.getX() * height + stepPos.getY());
            }

            if (isCorrectBranch(lastPos, goalHole, lineLength - 1, tempMoves)) {
                for (int k = 0; k < solutionLine.size() - 1; k++) {
                    Position pos = solutionLine.get(k);
                    if (direction == Direction.UP || direction == Direction.DOWN) {
                        boardState[pos.getX()][pos.getY()] = TileState.VERTICAL.getValue();
                    } else if (direction == Direction.RIGHT || direction == Direction.LEFT) {
                        boardState[pos.getX()][pos.getY()] = TileState.HORIZONTAL.getValue();
                    }
                }

                if (!(boardState[lastPos.getX()][lastPos.getY()] == TileState.HOLE.getValue())) {
                    boardState[lastPos.getX()][lastPos.getY()] = TileState.BALL.getValue();
                    ballNumbers[lastPos.getX()][lastPos.getY()] = lineLength - 1;
                    ballSource.put(lastPos, currentPos);
                } else {
                    solvedNumbers[lastPos.getX()][lastPos.getY()] = 1;
                    score -= 10;
                }
                solvedNumbers[currentPos.getX()][currentPos.getY()] = 1;
                return true;
            }
        }
        return false;
    }

    private boolean isValidPositionForPath(Position nextPosition, boolean isLastPosition) {
        return (positionIsEmpty(nextPosition) || (!isLastPosition && positionIsWater(nextPosition)));
    }

    private boolean positionIsEmpty(Position position) {
        return boardState[position.getX()][position.getY()] == TileState.EMPTY.getValue();
    }

    private boolean positionIsWater(Position position) {
        return boardState[position.getX()][position.getY()] == TileState.WATER.getValue();
    }

    private boolean positionIsUnusedHole(Position position) {
        return (boardState[position.getX()][position.getY()] == TileState.HOLE.getValue() && solvedNumbers[position.getX()][position.getY()] == 0);
    }

    private void printPlayableBoard(int[][] board) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int tile = board[x][y];
                String substString;
                switch (tile) {
                    case 0: substString = " "; break;
                    case 1: substString = "-"; break;
                    case 2: substString = "|"; break;
                    case 3: substString = "X"; break;
                    case 4: substString = ballNumbers[x][y] + ""; break;
                    case 5:
                        if (solvedNumbers[x][y] == 1) { substString = "S"; } else { substString = "H"; }
                        break;
                    default: substString = "ERROR";
                }
                System.out.print(substString + " ");
            }
            System.out.println();
        }
        System.out.println();
    }

    private boolean isSolved() {
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                if (boardState[i][j] == TileState.BALL.getValue()) {
                    if (solvedNumbers[i][j] == 0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean isInsideBounds(Position position) {
        return position.getX() >= 0 && position.getX() < width && position.getY() >= 0 && position.getY() < height;
    }
}
