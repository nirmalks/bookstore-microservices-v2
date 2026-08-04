package com.nirmalks.catalog_service.grpc;

import com.nirmalks.bookstore.catalog.grpc.CatalogGrpcServiceGrpc;
import com.nirmalks.bookstore.catalog.grpc.GetBookRequest;
import com.nirmalks.bookstore.catalog.grpc.GetBookResponse;
import com.nirmalks.bookstore.catalog.grpc.ValidateStockRequest;
import com.nirmalks.bookstore.catalog.grpc.ValidateStockResponse;
import com.nirmalks.catalog_service.book.dto.BookDto;
import com.nirmalks.catalog_service.book.service.BookService;
import exceptions.ResourceNotFoundException;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@GrpcService
public class CatalogGrpcServiceImpl extends CatalogGrpcServiceGrpc.CatalogGrpcServiceImplBase {

	private static final Logger logger = LoggerFactory.getLogger(CatalogGrpcServiceImpl.class);

	private final BookService bookService;

	public CatalogGrpcServiceImpl(BookService bookService) {
		this.bookService = bookService;
	}

	@Override
	public void getBook(GetBookRequest request, StreamObserver<GetBookResponse> responseObserver) {
		long bookId = request.getBookId();
		logger.info(">>> gRPC Request: GetBook for ID {}", bookId);

		try {
			BookDto book = bookService.getBookById(bookId);

			GetBookResponse.Builder builder = GetBookResponse.newBuilder()
				.setId(book.id() != null ? book.id() : 0L)
				.setTitle(book.title() != null ? book.title() : "")
				.setPrice(book.price() != null ? book.price() : 0.0)
				.setStock(book.stock())
				.setIsbn(book.isbn() != null ? book.isbn() : "")
				.setPublishedDate(book.publishedDate() != null ? book.publishedDate().toString() : "")
				.setDescription(book.description() != null ? book.description() : "")
				.setImagePath(book.imagePath() != null ? book.imagePath() : "");

			if (book.authorIds() != null) {
				builder.addAllAuthorIds(book.authorIds());
			}
			if (book.genreIds() != null) {
				builder.addAllGenreIds(book.genreIds());
			}

			responseObserver.onNext(builder.build());
			responseObserver.onCompleted();
			logger.info("<<< gRPC Response: Successfully returned book {}", bookId);
		}
		catch (ResourceNotFoundException ex) {
			logger.warn("<<< gRPC Response NOT_FOUND for book ID {}", bookId);
			responseObserver.onError(Status.NOT_FOUND.withDescription(ex.getMessage()).asRuntimeException());
		}
		catch (Exception ex) {
			logger.error("<<< gRPC Response INTERNAL error for book ID {}: {}", bookId, ex.getMessage(), ex);
			responseObserver.onError(Status.INTERNAL.withDescription(ex.getMessage()).asRuntimeException());
		}
	}

	@Override
	public void validateStock(ValidateStockRequest request, StreamObserver<ValidateStockResponse> responseObserver) {
		long bookId = request.getBookId();
		int requestedQuantity = request.getRequestedQuantity();
		logger.info(">>> gRPC Request: ValidateStock for book ID {} (Requested: {})", bookId, requestedQuantity);

		try {
			BookDto book = bookService.getBookById(bookId);
			boolean isAvailable = book.stock() >= requestedQuantity;

			ValidateStockResponse response = ValidateStockResponse.newBuilder()
				.setBookId(bookId)
				.setIsAvailable(isAvailable)
				.setCurrentStock(book.stock())
				.setMessage(isAvailable ? "Stock available" : "Insufficient stock available")
				.build();

			responseObserver.onNext(response);
			responseObserver.onCompleted();
		}
		catch (ResourceNotFoundException ex) {
			responseObserver.onError(Status.NOT_FOUND.withDescription(ex.getMessage()).asRuntimeException());
		}
		catch (Exception ex) {
			responseObserver.onError(Status.INTERNAL.withDescription(ex.getMessage()).asRuntimeException());
		}
	}

}
