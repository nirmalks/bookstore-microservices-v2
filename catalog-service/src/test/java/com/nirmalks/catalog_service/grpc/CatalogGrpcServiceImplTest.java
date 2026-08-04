package com.nirmalks.catalog_service.grpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import com.nirmalks.bookstore.catalog.grpc.GetBookRequest;
import com.nirmalks.bookstore.catalog.grpc.GetBookResponse;
import com.nirmalks.bookstore.catalog.grpc.ValidateStockRequest;
import com.nirmalks.bookstore.catalog.grpc.ValidateStockResponse;
import com.nirmalks.catalog_service.book.dto.BookDto;
import com.nirmalks.catalog_service.book.service.BookService;
import exceptions.ResourceNotFoundException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogGrpcServiceImplTest {

	@Mock
	private BookService bookService;

	@Mock
	private StreamObserver<GetBookResponse> getBookResponseObserver;

	@Mock
	private StreamObserver<ValidateStockResponse> validateStockResponseObserver;

	@InjectMocks
	private CatalogGrpcServiceImpl catalogGrpcServiceImpl;

	private BookDto testBook;

	@BeforeEach
	void setUp() {
		testBook = new BookDto(1L, "Clean Code", List.of(10L), 39.99, 50, "978-0132350884", LocalDate.of(2008, 8, 1),
				List.of(100L), "A Handbook of Agile Software Craftsmanship", "/images/clean_code.jpg");
	}

	@Test
	void getBook_returns_GetBookResponse_when_book_exists() {
		when(bookService.getBookById(1L)).thenReturn(testBook);

		GetBookRequest request = GetBookRequest.newBuilder().setBookId(1L).build();
		catalogGrpcServiceImpl.getBook(request, getBookResponseObserver);

		ArgumentCaptor<GetBookResponse> captor = ArgumentCaptor.forClass(GetBookResponse.class);
		verify(getBookResponseObserver).onNext(captor.capture());
		verify(getBookResponseObserver).onCompleted();

		GetBookResponse response = captor.getValue();
		assertEquals(1L, response.getId());
		assertEquals("Clean Code", response.getTitle());
		assertEquals(39.99, response.getPrice());
		assertEquals(50, response.getStock());
		assertEquals("978-0132350884", response.getIsbn());
	}

	@Test
	void getBook_returns_NOT_FOUND_error_when_book_does_not_exist() {
		when(bookService.getBookById(99L)).thenThrow(new ResourceNotFoundException("Book not found"));

		GetBookRequest request = GetBookRequest.newBuilder().setBookId(99L).build();
		catalogGrpcServiceImpl.getBook(request, getBookResponseObserver);

		ArgumentCaptor<Throwable> captor = ArgumentCaptor.forClass(Throwable.class);
		verify(getBookResponseObserver).onError(captor.capture());

		assertTrue(captor.getValue() instanceof StatusRuntimeException);
		StatusRuntimeException ex = (StatusRuntimeException) captor.getValue();
		assertEquals(Status.Code.NOT_FOUND, ex.getStatus().getCode());
	}

	@Test
	void validateStock_returns_is_available_true_when_stock_sufficient() {
		when(bookService.getBookById(1L)).thenReturn(testBook);

		ValidateStockRequest request = ValidateStockRequest.newBuilder().setBookId(1L).setRequestedQuantity(5).build();
		catalogGrpcServiceImpl.validateStock(request, validateStockResponseObserver);

		ArgumentCaptor<ValidateStockResponse> captor = ArgumentCaptor.forClass(ValidateStockResponse.class);
		verify(validateStockResponseObserver).onNext(captor.capture());
		verify(validateStockResponseObserver).onCompleted();

		ValidateStockResponse response = captor.getValue();
		assertTrue(response.getIsAvailable());
		assertEquals(50, response.getCurrentStock());
	}

	@Test
	void validateStock_returns_is_available_false_when_stock_insufficient() {
		when(bookService.getBookById(1L)).thenReturn(testBook);

		ValidateStockRequest request = ValidateStockRequest.newBuilder()
			.setBookId(1L)
			.setRequestedQuantity(100)
			.build();
		catalogGrpcServiceImpl.validateStock(request, validateStockResponseObserver);

		ArgumentCaptor<ValidateStockResponse> captor = ArgumentCaptor.forClass(ValidateStockResponse.class);
		verify(validateStockResponseObserver).onNext(captor.capture());
		verify(validateStockResponseObserver).onCompleted();

		ValidateStockResponse response = captor.getValue();
		assertFalse(response.getIsAvailable());
	}

}
