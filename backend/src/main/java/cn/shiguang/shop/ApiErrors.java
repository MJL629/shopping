// AI 辅助实现（Codex、ZCode）。把校验失败等常见异常转换成统一的错误响应，detail 用中文说明原因。
package cn.shiguang.shop;

import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 接口出错时的统一返回。
 *
 * <p>响应体是 RFC 7807 的 problem+json：status、detail，必要时附带 errors 属性。detail 是可以直接展示给用户的
 * 中文说明，前端读取的就是这个字段。
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ApiErrors {
  // 优先级必须高于 Spring 自带的 ProblemDetailsExceptionHandler，否则这里的方法不会被调用，
  // 接口会返回框架默认的英文说明（例如 "Invalid request content."）。

  /** 上传的图片超过大小限制。 */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ProblemDetail uploadTooLarge(MaxUploadSizeExceededException error) {
    return problem(HttpStatus.PAYLOAD_TOO_LARGE, "图片不能超过4MB，请压缩后重试。");
  }

  /**
   * 请求体没有通过校验（@Valid）。每个字段的中文说明写在请求记录的约束注解上，这里汇总后返回。
   *
   * <p>detail 是全部问题的汇总，供页面直接提示；errors 属性按字段列出，格式为 {field, message}。
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail invalidBody(MethodArgumentNotValidException error) {
    List<Map<String, String>> fields = new ArrayList<>();
    for (FieldError field : error.getBindingResult().getFieldErrors()) {
      fields.add(problem(field.getField(), field.getDefaultMessage()));
    }
    return withFields(fields, summary(fields));
  }

  /**
   * 地址栏里的参数没有通过校验，例如 page=0、sort=nothing；请求体与其他参数同时有问题时也走这里。
   *
   * <p>查询参数、路径参数和请求头由页面生成，用户一般看不到这些错误，所以 detail 只报出参数名； 带 @Valid 的请求体则给出各字段的具体说明。校验器的原始说明一律放在
   * errors 属性中，便于排查。
   */
  @ExceptionHandler(HandlerMethodValidationException.class)
  ProblemDetail invalidParameter(HandlerMethodValidationException error) {
    List<Map<String, String>> fields = new ArrayList<>();
    List<String> names = new ArrayList<>();
    List<Map<String, String>> bodyFields = new ArrayList<>();
    for (ParameterValidationResult result : error.getParameterValidationResults()) {
      MethodParameter parameter = result.getMethodParameter();
      boolean body = parameter.hasParameterAnnotation(Valid.class);
      String name = body ? parameter.getParameterName() : nameOf(parameter);
      if (body) {
        // 请求体：逐个字段给出约束注解上的中文说明。
        for (MessageSourceResolvable violation : result.getResolvableErrors()) {
          String field = violation instanceof FieldError fieldError ? fieldError.getField() : name;
          if (field != null) bodyFields.add(problem(field, violation.getDefaultMessage()));
        }
      } else if (name != null) {
        names.add(name);
        result.getResolvableErrors().forEach(v -> fields.add(problem(name, v.getDefaultMessage())));
      }
    }
    fields.addAll(bodyFields);
    String detail;
    if (!bodyFields.isEmpty()) {
      // 请求体里有字段填写有误时，优先说明具体原因。
      detail = summary(bodyFields);
    } else if (!names.isEmpty()) {
      detail = "请求参数不合法：" + String.join("、", names);
    } else {
      detail = "请求参数不合法";
    }
    return withFields(fields, detail);
  }

  /** 参数的类型无法转换，例如 page=abc。 */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ProblemDetail wrongType(MethodArgumentTypeMismatchException error) {
    return problem(HttpStatus.BAD_REQUEST, "请求参数 " + error.getName() + " 的格式不正确");
  }

  /** 缺少必需的请求头或查询参数。 */
  @ExceptionHandler(ServletRequestBindingException.class)
  ProblemDetail missing(ServletRequestBindingException error) {
    String detail = "缺少必要的请求信息，请刷新页面后重试";
    if (error instanceof MissingRequestHeaderException header) {
      detail = "缺少请求头 " + header.getHeaderName() + "，请刷新页面后重试";
    } else if (error instanceof MissingServletRequestParameterException parameter) {
      detail = "缺少请求参数 " + parameter.getParameterName();
    }
    return problem(HttpStatus.BAD_REQUEST, detail);
  }

  /** 请求体不是合法的 JSON，或者字段的类型不对（例如把数量写成了文字）。 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ProblemDetail unreadable(HttpMessageNotReadableException error) {
    return problem(HttpStatus.BAD_REQUEST, "提交的内容格式不正确，请检查后重试");
  }

  /** 请求头、查询参数或路径变量在接口中使用的名字，例如 Idempotency-Key、page。 */
  private static String nameOf(MethodParameter parameter) {
    String declared = "";
    RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
    if (header != null) declared = header.name().isEmpty() ? header.value() : header.name();
    RequestParam query = parameter.getParameterAnnotation(RequestParam.class);
    if (query != null) declared = query.name().isEmpty() ? query.value() : query.name();
    // 注解里没有写名字时，使用代码中的参数名。
    return declared.isEmpty() ? parameter.getParameterName() : declared;
  }

  private static Map<String, String> problem(String field, String message) {
    Map<String, String> problem = new LinkedHashMap<>();
    problem.put("field", field);
    problem.put("message", message);
    return problem;
  }

  private static ProblemDetail withFields(List<Map<String, String>> fields, String detail) {
    ProblemDetail result = problem(HttpStatus.BAD_REQUEST, detail);
    result.setProperty("errors", fields);
    return result;
  }

  private static ProblemDetail problem(HttpStatus status, String detail) {
    return ProblemDetail.forStatusAndDetail(status, detail);
  }

  /** 把各字段的问题合并成一句话；重复的说明只保留一次。 */
  private static String summary(List<Map<String, String>> fields) {
    String text =
        fields.stream()
            .map(field -> field.get("message"))
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.joining("；"));
    return text.isEmpty() ? "请检查必填项、输入格式和数值范围。" : text;
  }
}
