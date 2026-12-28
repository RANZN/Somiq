import XCTest

/// iOS Performance Benchmark Suite for Somiq (XCTest + XCTMetric).
/// Add this file to a `SomiqUITests` target in `iosApp/module.xcodeproj` to measure
/// launch, scrolling, CPU, memory, and transition budgets on iOS devices/simulators.
final class SomiqPerformanceTests: XCTestCase {

    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
    }

    /// 1. Cold Launch Performance
    func testColdLaunchPerformance() throws {
        let options = XCTMeasureOptions()
        options.iterationCount = 5
        measure(metrics: [XCTApplicationLaunchMetric()], options: options) {
            app.launch()
            app.terminate()
        }
    }

    /// 2. Launch-to-First-Frame & Memory Footprint
    func testLaunchMemoryAndCpuFootprint() throws {
        measure(metrics: [
            XCTApplicationLaunchMetric(waitUntilResponsive: true),
            XCTMemoryMetric(application: app),
            XCTCPUMetric(application: app),
            XCTClockMetric()
        ]) {
            app.launch()
        }
    }

    /// 3. Chat List & Conversation Scroll Deceleration Performance
    func testChatScrollPerformance() throws {
        app.launch()
        let scrollView = app.scrollViews.firstMatch
        XCTAssertTrue(scrollView.waitForExistence(timeout: 5))

        measure(metrics: [
            XCTOSSignpostMetric.scrollDecelerationMetric,
            XCTMemoryMetric(application: app)
        ]) {
            scrollView.swipeUp(velocity: .fast)
            scrollView.swipeDown(velocity: .fast)
        }
    }

    /// 4. Background -> Foreground Transition Latency
    func testBackgroundForegroundTransition() throws {
        app.launch()
        measure(metrics: [XCTClockMetric(), XCTCPUMetric(application: app)]) {
            XCUIDevice.shared.press(.home)
            app.activate()
        }
    }
}
