package service;

import model.Movie;
import repository.SqlCinemaRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

public class MovieService {
    private final SqlCinemaRepository repo = new SqlCinemaRepository();

    public void addMovie(Movie movie) throws SQLException {
        repo.saveMovie(movie);
    }

    public List<Movie> getNowShowingMovies() throws SQLException {
        return repo.getAllMovies().stream()
                .filter(m -> m.getStatus() == Movie.MovieStatus.NOW_SHOWING)
                .collect(Collectors.toList());
    }

    public List<Movie> getAllMovies() throws SQLException {
        return repo.getAllMovies();
    }
}
