package model;

public class Movie {
    public enum MovieStatus {
        NOW_SHOWING, STOPPED
    }

    private String movieId;
    private String title;
    private String genre;
    private int durationMinutes;
    private int ageRating;
    private MovieStatus status;

    public Movie(String movieId, String title, String genre, int durationMinutes, int ageRating, MovieStatus status) {
        this.movieId = movieId;
        this.title = title;
        this.genre = genre;
        this.durationMinutes = durationMinutes;
        this.ageRating = ageRating;
        this.status = status;
    }

    public String getMovieId() { return movieId; }
    public String getTitle() { return title; }
    public String getGenre() { return genre; }
    public int getDurationMinutes() { return durationMinutes; }
    public int getAgeRating() { return ageRating; }
    public MovieStatus getStatus() { return status; }
    public void setStatus(MovieStatus status) { this.status = status; }

    @Override
    public String toString() {
        return String.format("[%s] %s | %s | %d mins | %d+ | %s",
                movieId, title, genre, durationMinutes, ageRating,
                status == MovieStatus.NOW_SHOWING ? "Now Showing" : "Stopped");
    }
}
