package com.nirmalks.checkout_service.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.nirmalks.bookstore.catalog.grpc.CatalogGrpcServiceGrpc;
import com.nirmalks.bookstore.catalog.grpc.GetBookRequest;
import com.nirmalks.bookstore.catalog.grpc.GetBookResponse;
import com.nirmalks.checkout_service.common.BookDto;
import exceptions.ResourceNotFoundException;
import exceptions.ServiceUnavailableException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class CatalogServiceClientTest {

	@Mock
	private WebClient webClient;

	@Mock
	private WebClient.RequestHeadersUriSpec requestHeadersUriSpec;

	@Mock
	private WebClient.RequestHeadersSpec requestHeadersSpec;

	@Mock
	private WebClient.ResponseSpec responseSpec;

	@Mock
	private CatalogGrpcServiceGrpc.CatalogGrpcServiceBlockingStub catalogGrpcStub;

	@InjectMocks
	private CatalogServiceClient catalogServiceClient;

	private BookDto testBook;

	@BeforeEach
	void setUp() {
		testBook = new BookDto();
		testBook.setId(1L);
		testBook.setTitle("Test Book");
		testBook.setPrice(19.99);
		testBook.setStock(10);
	}

	@Test
	void getBook_returns_BookDto_when_gRPC_stub_succeeds() {
		GetBookResponse response = GetBookResponse.newBuilder()
			.setId(1L)
			.setTitle("Test gRPC Book")
			.setPrice(29.99)
			.setStock(15)
			.setIsbn("123-456")
			.build();

		when(catalogGrpcStub.getBook(any(GetBookRequest.class))).thenReturn(response);
		catalogServiceClient.setCatalogGrpcStub(catalogGrpcStub);

		BookDto result = catalogServiceClient.getBook(1L);

		assertNotNull(result);
		assertEquals(1L, result.getId());
		assertEquals("Test gRPC Book", result.getTitle());
		assertEquals(29.99, result.getPrice());
	}

	@Test
	void getBook_throws_ResourceNotFoundException_when_gRPC_returns_NOT_FOUND() {
		when(catalogGrpcStub.getBook(any(GetBookRequest.class)))
			.thenThrow(new StatusRuntimeException(Status.NOT_FOUND));
		catalogServiceClient.setCatalogGrpcStub(catalogGrpcStub);

		assertThrows(ResourceNotFoundException.class, () -> catalogServiceClient.getBook(1L));
	}

	@Test
	void getBook_falls_back_to_REST_when_gRPC_returns_UNAVAILABLE() {
		when(catalogGrpcStub.getBook(any(GetBookRequest.class)))
			.thenThrow(new StatusRuntimeException(Status.UNAVAILABLE));
		catalogServiceClient.setCatalogGrpcStub(catalogGrpcStub);

		when(webClient.get()).thenReturn(requestHeadersUriSpec);
		when(requestHeadersUriSpec.uri(anyString(), anyLong())).thenReturn(requestHeadersSpec);
		when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
		when(responseSpec.bodyToMono(BookDto.class)).thenReturn(Mono.just(testBook));

		BookDto result = catalogServiceClient.getBook(1L);

		assertNotNull(result);
		assertEquals(1L, result.getId());
		assertEquals("Test Book", result.getTitle());
	}

	@Test
	void getBook_returns_BookDto_via_REST_when_stub_is_null() {
		when(webClient.get()).thenReturn(requestHeadersUriSpec);
		when(requestHeadersUriSpec.uri(anyString(), anyLong())).thenReturn(requestHeadersSpec);
		when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
		when(responseSpec.bodyToMono(BookDto.class)).thenReturn(Mono.just(testBook));

		BookDto result = catalogServiceClient.getBook(1L);

		assertNotNull(result);
		assertEquals(testBook.getId(), result.getId());
		assertEquals(testBook.getTitle(), result.getTitle());
	}

	@Test
	void getBook_throws_ResourceNotFoundException_when_REST_returns_404() {
		when(webClient.get()).thenReturn(requestHeadersUriSpec);
		when(requestHeadersUriSpec.uri(anyString(), anyLong())).thenReturn(requestHeadersSpec);
		when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
		when(responseSpec.bodyToMono(BookDto.class)).thenReturn(Mono
			.error(WebClientResponseException.create(HttpStatus.NOT_FOUND.value(), "Not Found", null, null, null)));

		assertThrows(ResourceNotFoundException.class, () -> catalogServiceClient.getBook(1L));
	}

	@Test
	void getBookFallback_rethrows_ResourceNotFoundException_when_book_is_not_found() {
		ResourceNotFoundException ex = new ResourceNotFoundException("Not found");

		assertThrows(ResourceNotFoundException.class,
				() -> ReflectionTestUtils.invokeMethod(catalogServiceClient, "getBookFallback", 1L, ex));
	}

	@Test
	void getBookFallback_throws_ServiceUnavailableException_when_other_error_occurs() {
		RuntimeException ex = new RuntimeException("Something went wrong");

		assertThrows(ServiceUnavailableException.class,
				() -> ReflectionTestUtils.invokeMethod(catalogServiceClient, "getBookFallback", 1L, ex));
	}

}
