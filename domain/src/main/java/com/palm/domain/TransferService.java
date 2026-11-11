package com.palm.domain;

import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;
import com.palm.domain.model.request.TransferCreateRequest;

import java.util.List;

public interface TransferService {

    TransferRequest createTransfer(TransferCreateRequest request);

    TransferRequest getTransfer(Long transferId);

    /** Transfer history, newest first; optionally filtered by status. */
    List<TransferRequest> getHistory(TransferStatus status);
}
