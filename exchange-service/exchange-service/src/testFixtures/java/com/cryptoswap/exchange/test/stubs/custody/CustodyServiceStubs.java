package com.cryptoswap.exchange.test.stubs.custody;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

// custody-service as exchange-service sees it at creation: address validation and Deposit Address
// assignment, answered from custody-service-api's own contract types.
public class CustodyServiceStubs {

  private final WireMockServer server;
  private final ValidateAddressStubDefinition validation;
  private final AssignDepositAddressStubDefinition assignment;

  public CustodyServiceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.server = server;
    this.validation = new ValidateAddressStubDefinition(objectMapper, server);
    this.assignment = new AssignDepositAddressStubDefinition(objectMapper, server);
  }

  public void stubValidation(AddressValidationResponse response) {
    validation.respondsWith(new ValidateAddressRequest(response.asset(), response.address()), response);
  }

  public void stubValidationLate(AddressValidationResponse response, Duration delay) {
    validation.respondsLate(new ValidateAddressRequest(response.asset(), response.address()), response, delay);
  }

  public void stubValidationError(ValidateAddressRequest request, int status, ApiError error) {
    validation.respondsWithError(request, status, error);
  }

  public void stubValidationFault(ValidateAddressRequest request) {
    stubValidationFault(request, Fault.CONNECTION_RESET_BY_PEER);
  }

  public void stubValidationFault(ValidateAddressRequest request, Fault fault) {
    validation.respondsWithFault(request, fault);
  }

  public void stubAssignment(DepositAddressResponse response) {
    assignment.respondsWith(DepositAddressAssignment.of(response.exchangeId(), response.asset()), response);
  }

  // A creation makes its Exchange ID at random: assign the address to whichever Exchange asks.
  public void stubAssignmentForAnyExchange(AssetCode asset, String address) {
    assignment.respondsForAnyExchange(asset, address);
  }

  public void stubAssignmentFailureForAnyExchange(AssetCode asset, int status) {
    assignment.failsForAnyExchange(asset, status);
  }

  public void stubAssignmentForAnyExchangeOnTheSecondTry(AssetCode asset, String address) {
    assignment.respondsForAnyExchangeOnTheSecondTry(asset, address);
  }

  // The Exchange IDs assignments were asked for, in order.
  public List<UUID> assignedExchangeIds() {
    return assignment.exchangeIdsAsked();
  }

  public void stubAssignmentError(DepositAddressAssignment request, int status, ApiError error) {
    assignment.respondsWithError(request, status, error);
  }

  public void stubAssignmentFault(DepositAddressAssignment request, Fault fault) {
    assignment.respondsWithFault(request, fault);
  }

  public void stubAssignmentBody(DepositAddressAssignment request, int status, String body) {
    assignment.respondsWithBody(request, status, body);
  }

  public int validations(ValidateAddressRequest request) {
    return validation.calls(request);
  }

  public int assignments(DepositAddressAssignment request) {
    return assignment.calls(request);
  }

  // Every Deposit Address assignment, whatever the Exchange.
  public int assignments() {
    return server.findAll(anyRequestedFor(urlPathMatching("/internal/v1/exchanges/.*/deposit-address"))).size();
  }

  // Every address validation, whatever the address.
  public int validations() {
    return server.findAll(anyRequestedFor(urlPathMatching(ValidateAddressStubDefinition.PATH))).size();
  }
}
