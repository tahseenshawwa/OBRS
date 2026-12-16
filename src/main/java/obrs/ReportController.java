package obrs;

import static obrs.Database.*;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
class ReportController {
  final ReportModel model;

  ReportController(ReportModel model) {
    this.model = model;
  }

  @Admin
  @GetMapping("/admin")
  ModelAndView dashboard() {
    return page("admin", "metrics", model.dashboard(), "orders", model.recent());
  }

  @Admin
  @GetMapping("/admin/reports")
  ModelAndView getSalesReport(
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to) {
    if (to == null) to = LocalDate.now(ZoneOffset.UTC);
    if (from == null) from = to.withDayOfMonth(1);
    return page("report", "from", from, "to", to, "report", model.getSalesReport(from, to));
  }
}
