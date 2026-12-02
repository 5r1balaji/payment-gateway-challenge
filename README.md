# Instructions for candidates

This is the Java version of the Payment Gateway challenge. If you haven't already read this [README.md](https://github.com/cko-recruitment/) on the details of this exercise, please do so now.

## Requirements
- JDK 17
- Docker

## Template structure

src/ - A skeleton SpringBoot Application

test/ - Some simple JUnit tests

imposters/ - contains the bank simulator configuration. Don't change this

.editorconfig - don't change this. It ensures a consistent set of rules for submissions when reformatting code

docker-compose.yml - configures the bank simulator


## API Documentation
For documentation openAPI is included, and it can be found under the following url: **http://localhost:8090/swagger-ui/index.html**


**Feel free to change the structure of the solution, use a different library etc.**

Key Design decisions:

1. A 503 from simulator is propagated as 503 to the merchant
2. The Invalid error message is returned as 400 with message body containing status as Rejected along with other requests..
3. Design doesn't factor Idempotency or Resiliency or Concurrency as the requirement only focused on keeping it very minimal and meeting the functional requirements
4. The Authorisation code returned by bank is not saved as they be empty for a declined transaction. (TBD)
5. All the requests that reached the Acquiring bank return a 200 response.(includes Declined)
6. Payment Acknowledgement ID created by Payment Gateway is a UUID
7. Contains Wire mocks for interacting with Acquiring Bank