package com.example.backend.controller;

import com.example.backend.entity.MemberReceipt;
import com.example.backend.repository.MemberReceiptRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/member-receipts")
@CrossOrigin(origins = "http://localhost:5173")
public class MemberReceiptController {

    private final MemberReceiptRepository repository;

    public MemberReceiptController(MemberReceiptRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<MemberReceipt> getAll() {
        return repository.findAll();
    }

    @PostMapping
    public MemberReceipt create(@RequestBody MemberReceipt receipt, jakarta.servlet.http.HttpServletRequest http) {
        Object role = http.getAttribute("authRole");
        if (role != null && !role.toString().isBlank()) {
            receipt.setEnteredBy(role.toString());
        }
        return repository.save(receipt);
    }

    @PutMapping("/{id}")
    public ResponseEntity<MemberReceipt> update(
            @PathVariable Long id,
            @RequestBody MemberReceipt details) {
        return repository.findById(id)
                .map(existing -> {
                    existing.setReceiptNo(details.getReceiptNo());
                    existing.setReceiptDate(details.getReceiptDate());
                    existing.setCash(details.getCash());
                    existing.setAccountType(details.getAccountType());
                    existing.setBranch(details.getBranch());
                    existing.setAccountNo(details.getAccountNo());
                    existing.setChequeNo(details.getChequeNo());
                    existing.setMemberCode(details.getMemberCode());
                    existing.setMemberName(details.getMemberName());
                    existing.setRegularSavings(details.getRegularSavings());
                    existing.setBulletSavings(details.getBulletSavings());
                    existing.setSpecialSavings(details.getSpecialSavings());
                    existing.setSpecialSavingsAmount(details.getSpecialSavingsAmount());
                    existing.setSpecialSavingsMoreType(details.getSpecialSavingsMoreType());
                    existing.setSpecialSavingsMoreAmount(details.getSpecialSavingsMoreAmount());
                    existing.setLivelihoodLoanSupport1(details.getLivelihoodLoanSupport1());
                    existing.setServiceCost1(details.getServiceCost1());
                    existing.setLivelihoodLoanSupport2(details.getLivelihoodLoanSupport2());
                    existing.setServiceCost2(details.getServiceCost2());
                    existing.setHousingLoan(details.getHousingLoan());
                    existing.setHousingServiceCost(details.getHousingServiceCost());
                    existing.setTotal(details.getTotal());
                    existing.setDonation(details.getDonation());
                    existing.setJothiFund(details.getJothiFund());
                    existing.setRiskFund(details.getRiskFund());
                    existing.setDrrFund(details.getDrrFund());
                    existing.setSubsEntFee(details.getSubsEntFee());
                    existing.setSpecifiedProgFund(details.getSpecifiedProgFund());

                    existing.setMemberLife(details.getMemberLife());
                    existing.setSpouseLife(details.getSpouseLife());
                    existing.setLivestock(details.getLivestock());
                    existing.setHealth(details.getHealth());
                    existing.setPension(details.getPension());
                    existing.setEndowment(details.getEndowment());
                    existing.setCrop(details.getCrop());

                    existing.setTataAiaMember(details.getTataAiaMember());
                    existing.setTataAiaSpouse(details.getTataAiaSpouse());

                    existing.setLifeMember(details.getLifeMember());
                    existing.setLifeSpouse(details.getLifeSpouse());
                    existing.setMutualHealth(details.getMutualHealth());
                    existing.setMutualLivestock(details.getMutualLivestock());
                    existing.setMutualCrop(details.getMutualCrop());
                    existing.setFuneral(details.getFuneral());
                    existing.setAdmin(details.getAdmin());
                    existing.setNalam(details.getNalam());
                    existing.setAdditionalDetails(details.getAdditionalDetails());
                    return ResponseEntity.ok(repository.save(existing));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        repository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
