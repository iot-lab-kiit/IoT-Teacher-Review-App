import Shared
import XCTest

/// Proves the SKIE bridge: a StateFlow reads and collects from Swift, a sealed state becomes an
/// enum, and a Kotlin `suspend` function is `async`.
final class InteropSmokeTests: XCTestCase {
    func testStateFlowValueAndSealedStateReachSwift() async throws {
        let smoke = InteropSmoke()
        guard case .idle = onEnum(of: smoke.state.value) else {
            return XCTFail("expected the initial Idle state")
        }

        try await smoke.increment()

        guard case .counting(let counting) = onEnum(of: smoke.state.value) else {
            return XCTFail("expected Counting after increment")
        }
        XCTAssertEqual(counting.count, 1)
    }

    func testStateFlowEmitsAsAsyncSequence() async throws {
        let smoke = InteropSmoke()
        // A StateFlow conflates, so wait for the final value instead of counting emissions.
        let collector = Task { () -> Int32 in
            for await state in smoke.state {
                if case .counting(let counting) = onEnum(of: state), counting.count == 2 {
                    return counting.count
                }
            }
            return -1
        }

        try await smoke.increment()
        try await smoke.increment()

        let last = await collector.value
        XCTAssertEqual(last, 2)
    }
}
