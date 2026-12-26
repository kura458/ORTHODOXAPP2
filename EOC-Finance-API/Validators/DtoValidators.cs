using FluentValidation;
using EOC.Finance.API.Constants;
using EOC.Finance.API.DTOs;

namespace EOC.Finance.API.Validators
{
    public class LoginDtoValidator : AbstractValidator<LoginDto>
    {
        public LoginDtoValidator()
        {
            RuleFor(x => x.Email)
                .NotEmpty().WithMessage("Email is required.")
                .EmailAddress().WithMessage("Invalid email format.");

            RuleFor(x => x.Password)
                .NotEmpty().WithMessage("Password is required.");
        }
    }

    public class IncomeDtoValidator : AbstractValidator<IncomeDto>
    {
        public IncomeDtoValidator()
        {
            RuleFor(x => x.Amount)
                .GreaterThan(0).WithMessage("Income amount must be greater than zero.")
                .LessThanOrEqualTo(10000000).WithMessage("Transaction exceeds safety limit of 10M ETB.");

            RuleFor(x => x.Source)
                .NotEmpty().WithMessage("Income source is required.")
                .MaximumLength(200).WithMessage("Source description too long.");

            RuleFor(x => x.ChurchId)
                .NotEmpty().WithMessage("Church assignment is required.");
        }
    }

    public class ExpenseDtoValidator : AbstractValidator<ExpenseDto>
    {
        public ExpenseDtoValidator()
        {
            RuleFor(x => x.Amount)
                .GreaterThan(0).WithMessage("Expense amount must be greater than zero.");

            RuleFor(x => x.Recipient)
                .NotEmpty().WithMessage("Recipient name is required.");

            RuleFor(x => x.Category)
                .NotEmpty().WithMessage("Expense category is required.");
        }
    }

    public class CreateAccountDtoValidator : AbstractValidator<CreateAccountDto>
    {
        public CreateAccountDtoValidator()
        {
            RuleFor(x => x.Name)
                .NotEmpty().WithMessage("Name is required.")
                .MaximumLength(150);

            RuleFor(x => x.Email)
                .NotEmpty().WithMessage("Email is required.")
                .EmailAddress().WithMessage("Invalid email format.");

            RuleFor(x => x.RoleId)
                .InclusiveBetween(1, 9).WithMessage("RoleId must be between 1 and 9.");
        }
    }

    public class CompleteAccountSetupDtoValidator : AbstractValidator<CompleteAccountSetupDto>
    {
        public CompleteAccountSetupDtoValidator()
        {
            RuleFor(x => x.Email).NotEmpty().EmailAddress();
            RuleFor(x => x.SetupToken).NotEmpty();
            RuleFor(x => x.NewPassword)
                .NotEmpty()
                .MinimumLength(8).WithMessage("Password must be at least 8 characters.");
        }
    }

    public class PasswordResetRequestDtoValidator : AbstractValidator<PasswordResetRequestDto>
    {
        public PasswordResetRequestDtoValidator()
        {
            RuleFor(x => x.Email).NotEmpty().EmailAddress();
        }
    }

    public class VerifyPasswordResetOtpDtoValidator : AbstractValidator<VerifyPasswordResetOtpDto>
    {
        public VerifyPasswordResetOtpDtoValidator()
        {
            RuleFor(x => x.Email).NotEmpty().EmailAddress();
            RuleFor(x => x.Otp)
                .NotEmpty()
                .Matches(@"^\d{6}$").WithMessage("OTP must be a 6-digit code.");
        }
    }

    public class ConfirmPasswordResetDtoValidator : AbstractValidator<ConfirmPasswordResetDto>
    {
        public ConfirmPasswordResetDtoValidator()
        {
            RuleFor(x => x.Email).NotEmpty().EmailAddress();
            RuleFor(x => x.ResetToken).NotEmpty();
            RuleFor(x => x.NewPassword)
                .NotEmpty()
                .MinimumLength(8).WithMessage("Password must be at least 8 characters.");
        }
    }

    public class CreateIncomeRequestValidator : AbstractValidator<CreateIncomeRequest>
    {
        public CreateIncomeRequestValidator()
        {
            RuleFor(x => x.ChurchId).GreaterThan(0).When(x => x.ChurchId.HasValue);
            RuleFor(x => x.Amount).GreaterThan(0).LessThanOrEqualTo(10000000)
                .PrecisionScale(18, 2, true).WithMessage("Amount cannot have more than 2 decimal places.");
            RuleFor(x => x.Currency)
                .NotEmpty()
                .Must(c => SupportedCurrencies.IsSupported(SupportedCurrencies.Normalize(c)))
                .WithMessage("Unsupported currency code.");
            RuleFor(x => x.Source).NotEmpty().MaximumLength(200);
            RuleFor(x => x.Category).NotEmpty().MaximumLength(100);
            RuleFor(x => x.ClientTransactionId).MaximumLength(64);
        }
    }

    public class CreateExpenseRequestValidator : AbstractValidator<CreateExpenseRequest>
    {
        public CreateExpenseRequestValidator()
        {
            RuleFor(x => x.ChurchId).GreaterThan(0).When(x => x.ChurchId.HasValue);
            RuleFor(x => x.Amount).GreaterThan(0).LessThanOrEqualTo(10000000)
                .PrecisionScale(18, 2, true).WithMessage("Amount cannot have more than 2 decimal places.");
            RuleFor(x => x.Currency)
                .NotEmpty()
                .Must(c => SupportedCurrencies.IsSupported(SupportedCurrencies.Normalize(c)))
                .WithMessage("Unsupported currency code.");
            RuleFor(x => x.Recipient).NotEmpty().MaximumLength(200);
            RuleFor(x => x.Category).NotEmpty().MaximumLength(100);
            RuleFor(x => x.ClientTransactionId).MaximumLength(64);
        }
    }

    public class CreateContributionRequestValidator : AbstractValidator<CreateContributionRequest>
    {
        public CreateContributionRequestValidator()
        {
            RuleFor(x => x.ChurchId).GreaterThan(0);
            RuleFor(x => x.MemberId).GreaterThan(0);
            RuleFor(x => x.Amount).GreaterThan(0).LessThanOrEqualTo(10000000);
            RuleFor(x => x.Currency)
                .NotEmpty()
                .Must(c => SupportedCurrencies.IsSupported(SupportedCurrencies.Normalize(c)))
                .WithMessage("Unsupported currency code.");
            RuleFor(x => x.Category).NotEmpty().MaximumLength(100);
            RuleFor(x => x.ClientTransactionId).MaximumLength(64);
        }
    }

    public class PaymentCreateDtoValidator : AbstractValidator<PaymentCreateDto>
    {
        public PaymentCreateDtoValidator()
        {
            RuleFor(x => x.ChurchId).GreaterThan(0);
            RuleFor(x => x.OriginalAmount).GreaterThan(0);
            RuleFor(x => x.PaymentType).NotEmpty().MaximumLength(100);
            RuleFor(x => x.PaymentMethod).NotEmpty().MaximumLength(100);
            RuleFor(x => x.CurrencyCode)
                .NotEmpty()
                .Must(c => SupportedCurrencies.IsSupported(SupportedCurrencies.Normalize(c)))
                .WithMessage("Unsupported currency code.");
        }
    }

    public class PaymentInitiateDtoValidator : AbstractValidator<PaymentInitiateDto>
    {
        public PaymentInitiateDtoValidator()
        {
            RuleFor(x => x.ChurchId).GreaterThan(0);
            RuleFor(x => x.OriginalAmount).GreaterThan(0);
            RuleFor(x => x.PaymentType).NotEmpty().MaximumLength(100);
            RuleFor(x => x.PaymentMethod).NotEmpty().MaximumLength(100);
            RuleFor(x => x.CurrencyCode)
                .NotEmpty()
                .Must(c => SupportedCurrencies.IsSupported(SupportedCurrencies.Normalize(c)))
                .WithMessage("Unsupported currency code.");
        }
    }
}
