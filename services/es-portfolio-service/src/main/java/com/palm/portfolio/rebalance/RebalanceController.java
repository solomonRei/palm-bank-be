package com.palm.portfolio.rebalance;

import com.palm.portfolio.rebalance.RebalanceDtos.AccountModelResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.AssignModelRequest;
import com.palm.portfolio.rebalance.RebalanceDtos.DriftResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.EvaluationResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.ExecutionResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.ModelRequest;
import com.palm.portfolio.rebalance.RebalanceDtos.ModelResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.ProposalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Rebalancing", description = "Model portfolios, 5/25 drift bands, rebalancing proposals")
@RestController
@RequestMapping("/api/portfolio")
@RequiredArgsConstructor
public class RebalanceController {

    private final RebalanceService rebalance;

    @GetMapping("/models")
    public List<ModelResponse> models() {
        return rebalance.listModels();
    }

    @Operation(summary = "Create a model; targets + cashTargetPct must add up to 100")
    @PostMapping("/models")
    @ResponseStatus(HttpStatus.CREATED)
    public ModelResponse create(@Valid @RequestBody ModelRequest request) {
        return rebalance.createModel(request);
    }

    @GetMapping("/models/{id}")
    public ModelResponse model(@PathVariable Long id) {
        return rebalance.getModel(id);
    }

    @PutMapping("/models/{id}")
    public ModelResponse update(@PathVariable Long id, @Valid @RequestBody ModelRequest request) {
        return rebalance.updateModel(id, request);
    }

    @PutMapping("/accounts/{accountId}/model")
    public AccountModelResponse assign(@PathVariable Long accountId, @Valid @RequestBody AssignModelRequest request) {
        return rebalance.assign(accountId, request.modelId());
    }

    @Operation(summary = "Drift of every asset against the model and its tolerance band")
    @GetMapping("/accounts/{accountId}/drift")
    public DriftResponse drift(@PathVariable Long accountId) {
        return rebalance.drift(accountId);
    }

    @Operation(summary = "Trades that bring the account back to the model (SELL first, then BUY)")
    @PostMapping("/accounts/{accountId}/rebalance/proposal")
    public ProposalResponse proposal(@PathVariable Long accountId) {
        return rebalance.proposal(accountId);
    }

    @Operation(summary = "Simulated execution of the proposal at the last price")
    @PostMapping("/accounts/{accountId}/rebalance/execute")
    public ExecutionResponse execute(@PathVariable Long accountId) {
        return rebalance.execute(accountId);
    }

    @GetMapping("/accounts/{accountId}/rebalance/evaluations")
    public List<EvaluationResponse> evaluations(@PathVariable Long accountId) {
        return rebalance.evaluations(accountId);
    }
}
