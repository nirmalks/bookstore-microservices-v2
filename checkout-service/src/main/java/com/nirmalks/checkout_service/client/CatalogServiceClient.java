package com.nirmalks.checkout_service.client;

import java.time.LocalDate;

import com.nirmalks.bookstore.catalog.grpc.CatalogGrpcServiceGrpc;
import com.nirmalks.bookstore.catalog.grpc.GetBookRequest;
import com.nirmalks.bookstore.catalog.grpc.GetBookResponse;
import com.nirmalks.checkout_service.common.BookDto;
import exceptions.ResourceNotFoundException;
import exceptions.ServiceUnavailableException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Client for communicating with the Catalog Service. All Resilience4j patterns (Circuit
 * Breaker, Retry, Bulkhead, Rate Limiter) are applied here. Supports high-performance
 * gRPC with automatic REST fallback.
 */
@Service
public class CatalogServiceClient {

	private static final Logger logger = LoggerFactory.getLogger(CatalogServiceClient.class);

	private static final String CIRCUIT_BREAKER_NAME = "catalogService";

	private final WebClient catalogServiceWebClient;

	@GrpcClient("catalog-service")
	private CatalogGrpcServiceGrpc.CatalogGrpcServiceBlockingStub catalogGrpcStub;

	public CatalogServiceClient(@Qualifier("catalogServiceWebClient") WebClient catalogServiceWebClient) {
		this.catalogServiceWebClient = catalogServiceWebClient;
	}

	public void setCatalogGrpcStub(CatalogGrpcServiceGrpc.CatalogGrpcServiceBlockingStub catalogGrpcStub) {
		this.catalogGrpcStub = catalogGrpcStub;
	}

	@Retry(name = CIRCUIT_BREAKER_NAME, fallbackMethod = "getBookFallback")
	@CircuitBreaker(name = CIRCUIT_BREAKER_NAME)
	@RateLimiter(name = CIRCUIT_BREAKER_NAME)
	@Bulkhead(name = CIRCUIT_BREAKER_NAME)
	public BookDto getBook(Long bookId) {
		if (catalogGrpcStub != null) {
			try {
				logger.info(">>> ATTEMPT (gRPC): Fetching book with ID: {} from Catalog Service", bookId);
				GetBookRequest request = GetBookRequest.newBuilder().setBookId(bookId).build();
				GetBookResponse response = catalogGrpcStub.getBook(request);

				BookDto book = new BookDto();
				book.setId(response.getId());
				book.setTitle(response.getTitle());
				book.setPrice(response.getPrice());
				book.setStock(response.getStock());
				book.setIsbn(response.getIsbn());
				if (response.getPublishedDate() != null && !response.getPublishedDate().isEmpty()) {
					book.setPublishedDate(LocalDate.parse(response.getPublishedDate()));
				}
				book.setAuthorIds(response.getAuthorIdsList());
				book.setGenreIds(response.getGenreIdsList());
				book.setDescription(response.getDescription());
				book.setImagePath(response.getImagePath());

				logger.info("<<< SUCCESS (gRPC): Fetched book: {}", bookId);
				return book;
			}
			catch (StatusRuntimeException ex) {
				logger.warn("<<< gRPC Exception for book ID: {} - Status: {}", bookId, ex.getStatus().getCode());
				if (ex.getStatus().getCode() == Status.Code.NOT_FOUND) {
					throw new ResourceNotFoundException("Book not found for ID: " + bookId);
				}
				logger.warn("Falling back to REST for book ID: {}", bookId);
			}
		}

		return getBookViaRest(bookId);
	}

	private BookDto getBookViaRest(Long bookId) {
		logger.info(">>> ATTEMPT (REST): Fetching book with ID: {} from Catalog Service", bookId);
		try {
			BookDto book = catalogServiceWebClient.get()
				.uri("/api/v1/books/{id}", bookId)
				.retrieve()
				.bodyToMono(BookDto.class)
				.block();

			logger.info("<<< SUCCESS (REST): Fetched book: {}", bookId);
			return book;
		}
		catch (WebClientResponseException ex) {
			logger.warn("<<< FAILED (REST): WebClientResponseException for book ID: {} - Status: {}", bookId,
					ex.getStatusCode());
			if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
				throw new ResourceNotFoundException("Book not found for ID: " + bookId);
			}
			throw ex;
		}
		catch (Exception ex) {
			logger.warn("<<< FAILED (REST): {} for book ID: {} - Message: {}", ex.getClass().getSimpleName(), bookId,
					ex.getMessage());
			throw ex;
		}
	}

	@SuppressWarnings("unused")
	private BookDto getBookFallback(Long bookId, Throwable t) {
		logger.error("Catalog Service call failed for book ID: {}. Reason: {}", bookId, t.getMessage());

		if (t instanceof ResourceNotFoundException) {
			throw (ResourceNotFoundException) t;
		}

		throw new ServiceUnavailableException(
				"Catalog Service is currently unavailable. Cannot fetch book details. Please try again later.");
	}

}
